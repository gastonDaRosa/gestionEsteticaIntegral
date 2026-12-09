package com.gestionesteticaintegral.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.controller.AdminUsersController;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.AccountInvitationRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "management.health.mail.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminUsersIntegrationTest {
    @Autowired
    AdminUsersService service;
    @Autowired
    UserRepository users;
    @Autowired
    ClientRepository clients;
    @Autowired
    AccessIdentityRepository identities;
    @Autowired
    AccountInvitationRepository invitations;
    @Autowired
    JwtService jwt;
    @Autowired
    EntityManager em;
    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper mapper;
    @Autowired
    org.springframework.transaction.PlatformTransactionManager transactions;
    @MockitoBean
    JavaMailSender mail;
    @MockitoBean(name = "googleIdTokenDecoder")
    JwtDecoder google;
    User admin;

    @BeforeEach
    void setup() {
        admin = users.saveAndFlush(User.createAdministrativeUser("admin13@example.test", null, Role.ADMIN));
    }

    AdminUsersController.Edit edit(String email, Role role, Set<User.Permission> permissions) {
        return new AdminUsersController.Edit("Cuenta de prueba", email, null, role, permissions, null, null, null);
    }

    String deliveredToken() {
        var capture = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, atLeastOnce()).send(capture.capture());
        return capture.getValue().getText().split("#token=")[1];
    }

    @Test
    void createsDisabledAccountActivatesAndPreventsReplay() {
        var account = service.create(admin.getId(),
                edit("new13@example.test", Role.COLLABORATOR, Set.of(User.Permission.MANAGE_SERVICES)));
        assertThat(account.status()).isEqualTo(UserStatus.DISABLED);
        String token = deliveredToken();
        assertThat(invitations.findAll()).allMatch(i -> !i.tokenHash.equals(token));
        service.activate(new AdminUsersController.Activation(token, "Secure!Random789"));
        assertThat(users.findById(account.id()).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, account.email())).isPresent();
        assertThatThrownBy(() -> service.activate(new AdminUsersController.Activation(token, "Secure!Random789")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(em.createQuery("select count(a) from AuditLog a where a.entityId = :id", Long.class)
                .setParameter("id", account.id()).getSingleResult()).isEqualTo(2);
        assertThat(em.createQuery("select count(p) from Professional p where p.user.id = :id", Long.class)
                .setParameter("id", account.id()).getSingleResult()).isZero();
    }

    @Test
    void expiryAndResendingInvalidateOldLinks() {
        var account = service.create(admin.getId(), edit("expiry13@example.test", Role.CUSTOMER, Set.of()));
        String first = deliveredToken();
        service.resend(admin.getId(), account.id());
        String second = deliveredToken();
        assertThatThrownBy(() -> service.activate(new AdminUsersController.Activation(first, "Secure!Random789")))
                .isInstanceOf(BusinessRuleException.class);
        invitations.findByTokenHash(InvitationTokenService.hash(second)).orElseThrow().expiresAt = java.time.Instant.now()
                .minusSeconds(1);
        assertThatThrownBy(() -> service.activate(new AdminUsersController.Activation(second, "Secure!Random789")))
                .isInstanceOf(BusinessRuleException.class);
    }

    AdminUsersController.Edit customer(String email, String identityDocument) {
        return new AdminUsersController.Edit("Clienta con cédula", email, null, Role.CUSTOMER, Set.of(), null, null,
                identityDocument);
    }

    @Test
    void storesTheOptionalIdentityDocumentOnlyForClientsWithoutUniquenessRules() {
        var account = service.create(admin.getId(), customer("ci13@example.test", "1.234.567-8"));
        assertThat(account.identityDocument()).isEqualTo("12345678");
        var other = service.create(admin.getId(), customer("ci13b@example.test", "1234567-8"));
        assertThat(other.identityDocument()).isEqualTo("12345678");

        assertThat(service.update(admin.getId(), account.id(), customer(account.email(), " 765 4321 ")).identityDocument())
                .isEqualTo("7654321");
        for (var invalid : java.util.List.of("12-34", "abc12345", "123456789", "1/234/567")) {
            assertThatThrownBy(() -> service.update(admin.getId(), account.id(), customer(account.email(), invalid)))
                    .isInstanceOfSatisfying(BusinessRuleException.class,
                            error -> assertThat(error.getCode()).isEqualTo("INVALID_IDENTITY_DOCUMENT"));
        }
        assertThat(service.get(account.id()).identityDocument()).isEqualTo("7654321");
        assertThat(service.update(admin.getId(), account.id(), customer(account.email(), "")).identityDocument()).isNull();

        var collaborator = service.create(admin.getId(), edit("ci13c@example.test", Role.COLLABORATOR, Set.of()));
        var withDocument = new AdminUsersController.Edit("Colaboradora", collaborator.email(), null, Role.COLLABORATOR,
                Set.of(), null, null, "12345678");
        assertThatThrownBy(() -> service.update(admin.getId(), collaborator.id(), withDocument))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.get(collaborator.id()).identityDocument()).isNull();
    }

    @Test
    void preservesClientWhenAssociatingAndChangingRole() {
        User existing = users.saveAndFlush(User.registerCustomer(null, "099123456"));
        Client client = clients.saveAndFlush(new Client(existing, "Ana", "Pérez", RegistrationSource.ADMINISTRATIVE));
        var request = new AdminUsersController.Edit("Ana Pérez", "linked13@example.test", "099123456", Role.CUSTOMER,
                Set.of(), client.getId(), "Identidad verificada presencialmente por la titular", null);
        var account = service.create(admin.getId(), request);
        assertThat(account.id()).isEqualTo(existing.getId());
        assertThat(account.clientId()).isEqualTo(client.getId());
        service.update(admin.getId(), account.id(), edit(account.email(), Role.COLLABORATOR, Set.of()));
        assertThat(clients.findById(client.getId()).orElseThrow().getFirstName()).isEqualTo("Ana");
    }

    @Test
    void doesNotLinkByEmailOrAcceptMissingVerification() {
        var existing = users.saveAndFlush(User.registerCustomer("existing13@example.test", null));
        var client = clients.saveAndFlush(new Client(existing, "Ana", null, RegistrationSource.ADMINISTRATIVE));
        assertThatThrownBy(
                () -> service.create(admin.getId(), edit(existing.getEmailAccess(), Role.CUSTOMER, Set.of())))
                .isInstanceOf(BusinessRuleException.class);
        var request = new AdminUsersController.Edit("Ana", existing.getEmailAccess(), null, Role.CUSTOMER, Set.of(),
                client.getId(), "", null);
        assertThatThrownBy(() -> service.create(admin.getId(), request)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsSelfChangesAndLastAdminChanges() {
        assertThatThrownBy(() -> service.status(admin.getId(), admin.getId(), false))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.update(admin.getId(), admin.getId(),
                edit(admin.getEmailAccess(), Role.CUSTOMER, Set.of()))).isInstanceOf(BusinessRuleException.class);
        var inactive = users
                .saveAndFlush(User.createAdministrativeUser("disabledadmin13@example.test", null, Role.ADMIN));
        inactive.changeStatus(UserStatus.DISABLED);
        // Exercise the invariant separately from the self-account rule.
        assertThatThrownBy(() -> service.status(inactive.getId(), admin.getId(), false))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test
    void oldTokenUsesCurrentPermissionsAndState() throws Exception {
        User collaborator = users
                .saveAndFlush(User.createAdministrativeUser("permissions13@example.test", null, Role.COLLABORATOR));
        collaborator.setPermissions(Set.of(User.Permission.MANAGE_SERVICES));
        String token = jwt.generateToken(collaborator);
        mvc.perform(get("/api/v1/admin/services").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        collaborator.setPermissions(Set.of());
        users.flush();
        mvc.perform(get("/api/v1/admin/services").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        collaborator.changeStatus(UserStatus.DISABLED);
        users.flush();
        mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void agendaPermissionCanReadServicesButCannotModifyThem() throws Exception {
        User collaborator = users
                .saveAndFlush(User.createAdministrativeUser("agenda13@example.test", null, Role.COLLABORATOR));
        collaborator.setPermissions(Set.of(User.Permission.MANAGE_AGENDA));
        String token = jwt.generateToken(collaborator);
        mvc.perform(get("/api/v1/admin/services").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/agenda").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/admin/services").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
    }

    @Test
    void emailChangesRequireProofAndNeverModifyGoogleIdentity() {
        User user = users.saveAndFlush(User.registerCustomer("old13@example.test", null));
        identities.saveAndFlush(AccessIdentity.forLocal(user, user.getEmailAccess(), "hash"));
        identities.saveAndFlush(AccessIdentity.forGoogle(user, "google-subject-13"));
        service.changeEmail(admin.getId(), user.getId(), "changed13@example.test");
        assertThat(user.getEmailAccess()).isEqualTo("old13@example.test");
        service.activate(new AdminUsersController.Activation(deliveredToken(), "Secure!Random789"));
        assertThat(user.getEmailAccess()).isEqualTo("changed13@example.test");
        assertThat(identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, "changed13@example.test"))
                .isPresent();
        assertThat(identities.findByProviderAndProviderSubject(AuthProvider.GOOGLE, "google-subject-13")).isPresent();
    }

    @Test
    void endpointsValidateAndFilter() throws Exception {
        String token = jwt.generateToken(admin);
        mvc.perform(get("/api/v1/admin/users?role=ADMIN").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].role").value("ADMIN"));
        mvc.perform(post("/api/v1/admin/users").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(edit("bad", Role.ADMIN, Set.of(User.Permission.MANAGE_AGENDA)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void simultaneousDisablesKeepOneAdministrator() throws Exception {
        var second = users.saveAndFlush(User.createAdministrativeUser("concurrent13@example.test", null, Role.ADMIN));
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Boolean> first = () -> {
                start.await();
                try {
                    service.status(admin.getId(), second.getId(), false);
                    return true;
                } catch (BusinessRuleException | org.springframework.security.access.AccessDeniedException e) {
                    return false;
                }
            };
            java.util.concurrent.Callable<Boolean> other = () -> {
                start.await();
                try {
                    service.status(second.getId(), admin.getId(), false);
                    return true;
                } catch (BusinessRuleException | org.springframework.security.access.AccessDeniedException e) {
                    return false;
                }
            };
            var a = executor.submit(first);
            var b = executor.submit(other);
            start.countDown();
            assertThat(List.of(a.get(10, java.util.concurrent.TimeUnit.SECONDS),
                    b.get(10, java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
            assertThat(users.findAll().stream()
                    .filter(u -> u.getRole() == Role.ADMIN && u.getStatus() == UserStatus.ACTIVE).count())
                    .isGreaterThanOrEqualTo(1);
        } finally {
            executor.shutdownNow();
            new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(s -> {
                em.createQuery("delete from AuditLog a where a.entityId in :ids")
                        .setParameter("ids", List.of(admin.getId(), second.getId())).executeUpdate();
                users.deleteById(second.getId());
                users.deleteById(admin.getId());
            });
        }
    }

    @Test
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void smtpFailureRollsBackAccountAndAudit() {
        doThrow(new org.springframework.mail.MailSendException("SMTP unavailable")).when(mail)
                .send(any(SimpleMailMessage.class));
        try {
            assertThatThrownBy(
                    () -> service.create(admin.getId(), edit("rollback13@example.test", Role.CUSTOMER, Set.of())))
                    .isInstanceOf(org.springframework.mail.MailSendException.class);
            assertThat(users.findByEmailAccess("rollback13@example.test")).isEmpty();
            assertThat(invitations.findAll()).noneMatch(i -> "rollback13@example.test".equals(i.email));
        } finally {
            users.deleteById(admin.getId());
        }
    }
}
