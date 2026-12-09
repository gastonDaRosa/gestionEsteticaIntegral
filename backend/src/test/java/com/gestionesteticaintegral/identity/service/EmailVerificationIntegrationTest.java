package com.gestionesteticaintegral.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.InvitationPurpose;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.controller.AdminUsersController;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.AccountInvitationRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import jakarta.persistence.EntityManager;

/** CU04 - Verificación del correo en el registro con contraseña. No bloquea el ingreso. */
@SpringBootTest(properties = "management.health.mail.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class EmailVerificationIntegrationTest {

    private static final String PASSWORD = "Clave.Segura.2026";

    @Autowired
    EmailVerificationService service;
    @Autowired
    PasswordRecoveryService recovery;
    @Autowired
    AdminUsersService adminUsers;
    @Autowired
    RegistrationService registration;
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
    @Autowired
    tools.jackson.databind.ObjectMapper json;
    @MockitoBean
    JavaMailSender mail;
    @MockitoBean(name = "googleIdTokenDecoder")
    JwtDecoder google;

    /** Registro por la API, como lo hace el sitio. Devuelve el access token. */
    String register(String email, String phone) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"firstName":"Ana","lastName":"Pérez","email":"%s","phone":"%s",
                         "password":"%s","consentAccepted":true,"privacyPolicyVersion":"1.0"}
                        """.formatted(email, phone, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("accessToken").asText();
    }

    User user(String email) {
        return users.findByEmailAccess(email).orElseThrow();
    }

    SimpleMailMessage lastMail() {
        var capture = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, atLeastOnce()).send(capture.capture());
        return capture.getValue();
    }

    String deliveredToken() {
        return lastMail().getText().split("#token=")[1].split("\\s")[0];
    }

    void confirmViaApi(String token, int expectedStatus) throws Exception {
        mvc.perform(post("/api/v1/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void localRegistrationSendsLinkAndConfirmingVerifiesTheEmail() throws Exception {
        String accessToken = register("verifica04@example.test", "099100401");

        assertThat(lastMail().getTo()).containsExactly("verifica04@example.test");
        assertThat(lastMail().getText()).contains("/verificar-correo#token=");
        assertThat(user("verifica04@example.test").isEmailVerified()).isFalse();
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(false));

        String token = deliveredToken();
        assertThat(invitations.findAll()).allMatch(i -> !i.tokenHash.equals(token));   // solo se guarda el hash
        confirmViaApi(token, 204);

        em.flush();
        em.clear();
        assertThat(user("verifica04@example.test").isEmailVerified()).isTrue();
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(jsonPath("$.emailVerified").value(true));
        assertThat(em.createQuery("select count(a) from AuditLog a where a.entityId = :id and a.entity = 'User:VERIFY_EMAIL'",
                Long.class).setParameter("id", user("verifica04@example.test").getId()).getSingleResult()).isEqualTo(1);
    }

    @Test
    void aLinkWorksOnlyOnce() throws Exception {
        register("unavez04@example.test", "099100402");
        String token = deliveredToken();

        confirmViaApi(token, 204);
        mvc.perform(post("/api/v1/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TOKEN"));
        confirmViaApi("inventado", 422);
    }

    @Test
    void registrationSucceedsEvenIfTheMailFails() throws Exception {
        doThrow(new MailSendException("SMTP caído")).when(mail).send(any(SimpleMailMessage.class));

        register("sinmail04@example.test", "099100403");

        assertThat(user("sinmail04@example.test").isEmailVerified()).isFalse();
    }

    @Test
    void resendIssuesANewLinkAndInvalidatesThePreviousOne() throws Exception {
        register("reenvio04@example.test", "099100404");
        String first = deliveredToken();
        User u = user("reenvio04@example.test");
        // Simula que el primer enlace se pidió hace más de 1 minuto
        invitations.findByUserIdAndUsedAtIsNull(u.getId())
                .forEach(i -> i.expiresAt = i.expiresAt.minusSeconds(120));
        clearInvocations(mail);

        service.resend(u.getId());

        String second = deliveredToken();
        assertThat(second).isNotEqualTo(first);
        assertThatThrownBy(() -> service.confirm(first)).isInstanceOf(BusinessRuleException.class);
        service.confirm(second);
        assertThat(user("reenvio04@example.test").isEmailVerified()).isTrue();
    }

    @Test
    void resendWithinOneMinuteOrWhenAlreadyVerifiedSendsNothing() throws Exception {
        String accessToken = register("frenado04@example.test", "099100405");
        clearInvocations(mail);

        mvc.perform(post("/api/v1/users/me/email-verification").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isAccepted());
        verify(mail, never()).send(any(SimpleMailMessage.class));

        User verified = users.saveAndFlush(User.registerCustomer("yaverificada04@example.test", null));
        verified.markEmailVerified(java.time.Instant.now());
        service.resend(verified.getId());
        verify(mail, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void resendRequiresASession() throws Exception {
        mvc.perform(post("/api/v1/users/me/email-verification")).andExpect(status().isUnauthorized());
    }

    @Test
    void aLinkSentToAnOldEmailNoLongerVerifies() throws Exception {
        register("viejo04@example.test", "099100406");
        String token = deliveredToken();
        User u = user("viejo04@example.test");

        u.updateContact("nuevo04@example.test", u.getPhone());

        assertThatThrownBy(() -> service.confirm(token)).isInstanceOf(BusinessRuleException.class);
        assertThat(u.isEmailVerified()).isFalse();
    }

    @Test
    void verificationLinksAreNotAcceptedToActivateOrResetPasswords() throws Exception {
        register("cruzado04@example.test", "099100407");
        String token = deliveredToken();

        assertThatThrownBy(() -> adminUsers.activate(new AdminUsersController.Activation(token, "Otra.Clave.2026")))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> recovery.confirm(token, "Otra.Clave.2026"))
                .isInstanceOf(BusinessRuleException.class);
        // El enlace sigue sirviendo para lo suyo
        service.confirm(token);
    }

    @Test
    void resettingThePasswordFromTheEmailAlsoVerifiesIt() throws Exception {
        register("recupera04@example.test", "099100408");
        clearInvocations(mail);

        recovery.request("recupera04@example.test");
        recovery.confirm(deliveredToken(), "Nueva.Clave.2026");

        assertThat(user("recupera04@example.test").isEmailVerified()).isTrue();
    }

    @Test
    void googleAccountsAreVerifiedFromTheStart() {
        User u = registration.registerWithGoogle("google-sub-04",
                new NewCustomerData("google04@example.test", null, "Ana", "Pérez", "1.0"));

        assertThat(u.isEmailVerified()).isTrue();
        verify(mail, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void changingTheEmailClearsTheVerification() {
        User u = users.saveAndFlush(User.registerCustomer("cambia04@example.test", null));
        identities.saveAndFlush(AccessIdentity.forLocal(u, "cambia04@example.test", encoder.encode(PASSWORD)));
        u.markEmailVerified(java.time.Instant.now());

        u.updateContact("cambia04@example.test", "099100409");   // mismo correo: se conserva
        assertThat(u.isEmailVerified()).isTrue();
        u.updateContact("otro04@example.test", "099100409");
        assertThat(u.isEmailVerified()).isFalse();
        assertThat(InvitationPurpose.EMAIL_VERIFICATION.validity()).hasHours(24);
    }
}
