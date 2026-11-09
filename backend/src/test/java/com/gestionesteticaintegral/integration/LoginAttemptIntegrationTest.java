package com.gestionesteticaintegral.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.LoginAttemptRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import io.micrometer.core.instrument.MeterRegistry;

/** Issue #98: bloqueo temporal tras 5 logins fallidos seguidos. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
// Sin @Transactional: cada login usa su propia transacción, como en producción,
// y los fallos se guardan en otra aparte. Los datos se borran en @AfterEach.
class LoginAttemptIntegrationTest {

    private static final String EMAIL = "lockout@example.test";
    private static final String PASSWORD = "tulipan-rojo-2026";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired AccessIdentityRepository identities;
    @Autowired LoginAttemptRepository attempts;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired MeterRegistry meterRegistry;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    @BeforeEach
    void createLocalAccount() {
        User user = users.saveAndFlush(User.registerCustomer(EMAIL, "+59899111222"));
        identities.saveAndFlush(AccessIdentity.forLocal(user, EMAIL, passwordEncoder.encode(PASSWORD)));
    }

    @AfterEach
    void cleanUp() {
        attempts.deleteAllInBatch();
        users.findByEmailAccess(EMAIL).ifPresent(user -> {
            identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, EMAIL).ifPresent(identities::delete);
            users.delete(user);
        });
    }

    @Test
    void sixthAttemptIsRejectedEvenWithCorrectPassword() throws Exception {
        failTimes(EMAIL, 5);

        login(EMAIL, PASSWORD)
                .andExpect(status().isUnauthorized())
                // Mismo mensaje que una contraseña incorrecta: no revela el bloqueo.
                .andExpect(jsonPath("$.detail").value("Email o contraseña incorrectos"));
    }

    @Test
    void canLoginAgainOnceLockExpires() throws Exception {
        failTimes(EMAIL, 5);
        // Simula que pasaron los 15 minutos.
        jdbc.update("update login_attempts set locked_until = ? where email = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)), EMAIL);

        login(EMAIL, PASSWORD).andExpect(status().isOk());
        assertThat(attempts.findById(EMAIL)).isEmpty();
    }

    @Test
    void successfulLoginResetsConsecutiveFailures() throws Exception {
        failTimes(EMAIL, 4);
        login(EMAIL, PASSWORD).andExpect(status().isOk());
        failTimes(EMAIL, 4);

        login(EMAIL, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void lockIsCountedAsSecurityMetric() throws Exception {
        double before = meterRegistry.counter("auth.login.lockouts").count();

        failTimes(EMAIL, 5);

        assertThat(meterRegistry.counter("auth.login.lockouts").count()).isEqualTo(before + 1);
    }

    @Test
    void unknownEmailsAreCountedToo() throws Exception {
        failTimes("nobody@example.test", 5);

        assertThat(attempts.findById("nobody@example.test"))
                .hasValueSatisfying(a -> assertThat(a.isLockedAt(Instant.now())).isTrue());
    }

    @Test
    void emailIsNormalizedBeforeCounting() throws Exception {
        failTimes("LockOut@Example.TEST", 5);

        login(EMAIL, PASSWORD).andExpect(status().isUnauthorized());
    }

    private void failTimes(String email, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            login(email, "contraseña-incorrecta").andExpect(status().isUnauthorized());
        }
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s"}""".formatted(email, password)));
    }
}
