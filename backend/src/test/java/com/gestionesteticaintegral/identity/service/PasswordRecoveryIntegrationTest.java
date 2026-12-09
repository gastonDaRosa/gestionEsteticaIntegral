package com.gestionesteticaintegral.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.InvitationPurpose;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.controller.AdminUsersController;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.AccountInvitationRepository;
import com.gestionesteticaintegral.repository.LoginAttemptRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import jakarta.persistence.EntityManager;

/** CU07 - Recuperar el acceso (issue #50, cubre también #99). */
@SpringBootTest(properties = "management.health.mail.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class PasswordRecoveryIntegrationTest {

    private static final String OLD_PASSWORD = "Vieja.Clave.2026";
    private static final String NEW_PASSWORD = "Nueva.Clave.2026";
    /** El bloqueo por intentos se guarda en una transacción propia: se limpia después del rollback del test. */
    private static final String LOCKED_EMAIL = "bloqueada50@example.test";

    @Autowired
    PasswordRecoveryService service;
    @Autowired
    AdminUsersService adminUsers;
    @Autowired
    LoginAttemptService loginAttempts;
    @Autowired
    LoginAttemptRepository loginAttemptRows;
    @Autowired
    UserRepository users;
    @Autowired
    AccessIdentityRepository identities;
    @Autowired
    AccountInvitationRepository invitations;
    @Autowired
    PasswordEncoder encoder;
    @Autowired
    EntityManager em;
    @Autowired
    MockMvc mvc;
    @MockitoBean
    JavaMailSender mail;
    @MockitoBean(name = "googleIdTokenDecoder")
    JwtDecoder google;

    @AfterTransaction
    void removeLoginAttempts() {
        loginAttemptRows.findById(LOCKED_EMAIL).ifPresent(loginAttemptRows::delete);
    }

    User localUser(String email) {
        User u = users.saveAndFlush(User.registerCustomer(email, null));
        identities.saveAndFlush(AccessIdentity.forLocal(u, email, encoder.encode(OLD_PASSWORD)));
        return u;
    }

    User googleUser(String email) {
        User u = users.saveAndFlush(User.registerCustomer(email, null));
        identities.saveAndFlush(AccessIdentity.forGoogle(u, "google-sub-" + email));
        return u;
    }

    SimpleMailMessage lastMail() {
        var capture = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, atLeastOnce()).send(capture.capture());
        return capture.getValue();
    }

    String deliveredToken() {
        return lastMail().getText().split("#token=")[1].split("\\s")[0];
    }

    String passwordHash(String email) {
        return identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, email).orElseThrow().getPasswordHash();
    }

    @Test
    void unknownEmailSendsNothingAndDoesNotFail() {
        assertThatCode(() -> service.request("noexiste50@example.test")).doesNotThrowAnyException();
        verify(mail, never()).send(any(SimpleMailMessage.class));
        assertThat(invitations.findAll()).noneMatch(i -> i.purpose == InvitationPurpose.PASSWORD_RESET);
    }

    @Test
    void localAccountReceivesLinkAndChangesPassword() {
        User u = localUser("local50@example.test");

        service.request("  Local50@Example.test ");   // se normaliza el email
        String token = deliveredToken();
        assertThat(lastMail().getTo()).containsExactly("local50@example.test");
        assertThat(invitations.findAll()).allMatch(i -> !i.tokenHash.equals(token));   // solo se guarda el hash

        service.confirm(token, NEW_PASSWORD);

        assertThat(encoder.matches(NEW_PASSWORD, passwordHash("local50@example.test"))).isTrue();
        assertThat(encoder.matches(OLD_PASSWORD, passwordHash("local50@example.test"))).isFalse();
        assertThat(em.createQuery("select count(a) from AuditLog a where a.entityId = :id and a.entity = 'User:PASSWORD_RESET'",
                Long.class).setParameter("id", u.getId()).getSingleResult()).isEqualTo(1);
        assertThat(lastMail().getText()).contains("se cambió correctamente");
    }

    @Test
    void tokenCanBeUsedOnlyOnce() {
        localUser("unuso50@example.test");
        service.request("unuso50@example.test");
        String token = deliveredToken();
        service.confirm(token, NEW_PASSWORD);

        assertThatThrownBy(() -> service.confirm(token, "Otra.Clave.2026"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_RECOVERY_TOKEN");
        assertThat(encoder.matches(NEW_PASSWORD, passwordHash("unuso50@example.test"))).isTrue();
    }

    @Test
    void expiredTokenIsRejected() {
        localUser("vencido50@example.test");
        service.request("vencido50@example.test");
        String token = deliveredToken();
        invitations.findByTokenHash(InvitationTokenService.hash(token)).orElseThrow().expiresAt = Instant.now()
                .minusSeconds(1);

        assertThatThrownBy(() -> service.confirm(token, NEW_PASSWORD))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_RECOVERY_TOKEN");
        assertThat(encoder.matches(OLD_PASSWORD, passwordHash("vencido50@example.test"))).isTrue();
    }

    @Test
    void recoveryTokenExpiresInOneHour() {
        localUser("unahora50@example.test");
        service.request("unahora50@example.test");
        var invitation = invitations.findByTokenHash(InvitationTokenService.hash(deliveredToken())).orElseThrow();

        assertThat(invitation.purpose).isEqualTo(InvitationPurpose.PASSWORD_RESET);
        assertThat(invitation.expiresAt).isBetween(Instant.now().plusSeconds(3500), Instant.now().plusSeconds(3600));
    }

    @Test
    void googleOnlyAccountIsToldToUseGoogle() {
        googleUser("google50@example.test");
        service.request("google50@example.test");

        assertThat(lastMail().getText()).contains("Continuar con Google").doesNotContain("#token=");
        assertThat(invitations.findAll()).noneMatch(i -> i.purpose == InvitationPurpose.PASSWORD_RESET);
    }

    @Test
    void disabledAccountSendsNothing() {
        User u = localUser("deshabilitada50@example.test");
        u.changeStatus(UserStatus.DISABLED);

        service.request("deshabilitada50@example.test");

        verify(mail, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void secondRequestWithinOneMinuteSendsNoNewMail() {
        localUser("spam50@example.test");
        service.request("spam50@example.test");
        service.request("spam50@example.test");

        verify(mail, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void invitationTokensAndRecoveryTokensAreNotInterchangeable() {
        localUser("cruce50@example.test");
        service.request("cruce50@example.test");
        String recoveryToken = deliveredToken();

        assertThatThrownBy(() -> adminUsers.activate(new AdminUsersController.Activation(recoveryToken, NEW_PASSWORD)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(identities.findAll()).filteredOn(i -> i.getProviderSubject().equals("cruce50@example.test"))
                .hasSize(1);
    }

    @Test
    void passwordCannotContainTheEmail() {
        localUser("martina50@example.test");
        service.request("martina50@example.test");
        String token = deliveredToken();

        assertThatThrownBy(() -> service.confirm(token, "Martina50.2026!"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "PASSWORD_CONTAINS_EMAIL");
    }

    @Test
    void resetUnlocksAccountBlockedByFailedLogins() {
        localUser(LOCKED_EMAIL);
        for (int i = 0; i < 5; i++) loginAttempts.recordFailure(LOCKED_EMAIL);
        assertThat(loginAttempts.isBlocked(LOCKED_EMAIL)).isTrue();

        service.request(LOCKED_EMAIL);
        service.confirm(deliveredToken(), NEW_PASSWORD);

        em.clear();   // el DELETE masivo no actualiza la entidad que isBlocked ya había leído en este test
        assertThat(loginAttempts.isBlocked(LOCKED_EMAIL)).isFalse();
    }

    @Test
    void smtpFailureDoesNotRevealTheAccount() {
        localUser("smtp50@example.test");
        doThrow(new MailSendException("SMTP unavailable")).when(mail).send(any(SimpleMailMessage.class));

        assertThatCode(() -> service.request("smtp50@example.test")).doesNotThrowAnyException();
    }

    @Test
    void endpointsAnswerTheSameAndValidate() throws Exception {
        mvc.perform(post("/api/v1/auth/password-recovery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"noexiste50@example.test\"}"))
                .andExpect(status().isAccepted());

        localUser("http50@example.test");
        mvc.perform(post("/api/v1/auth/password-recovery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"http50@example.test\"}"))
                .andExpect(status().isAccepted());

        mvc.perform(post("/api/v1/auth/password-recovery").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"no-es-un-email\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/auth/password-recovery/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"inventado\",\"password\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_RECOVERY_TOKEN"));

        mvc.perform(post("/api/v1/auth/password-recovery/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"inventado\",\"password\":\"corta\"}"))
                .andExpect(status().isBadRequest());
    }
}
