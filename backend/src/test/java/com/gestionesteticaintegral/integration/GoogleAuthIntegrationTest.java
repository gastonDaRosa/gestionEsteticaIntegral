package com.gestionesteticaintegral.integration;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import tools.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
// Cada escenario revierte sus cambios en la base de pruebas.
@Transactional
class GoogleAuthIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ClientRepository clients;
    @Autowired AccessIdentityRepository identities;
    @Autowired JwtService jwtService;
    @Autowired ObjectMapper objectMapper;
    @Autowired EntityManager entityManager;
    // Sustituye únicamente la validación externa; servicios, seguridad y persistencia son reales.
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder decoder;

    @Test
    void registersClientAndReturnsUsableApplicationToken() throws Exception {
        Instant issuedAt = Instant.parse("2030-01-01T12:00:00Z");
        // Simula los datos de Google sin cuentas reales ni llamadas de red.
        when(decoder.decode("google-test-token")).thenReturn(Jwt.withTokenValue("google-test-token")
                .header("alg", "RS256").subject("google-test-subject")
                .issuedAt(issuedAt).expiresAt(issuedAt.plusSeconds(3600))
                .claim("email", "client@example.test").claim("email_verified", true)
                .claim("given_name", "Ana").claim("family_name", "Prueba").build());

        var result = mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON).content("""
                {"idToken":"google-test-token","consentAccepted":true,"privacyPolicyVersion":"1.0"}
                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("accessToken").isNotEmpty())
                .andExpect(jsonPath("tokenType").value("Bearer"))
                .andExpect(jsonPath("newAccount").value(true))
                .andReturn();

        // Recarga los datos persistidos y valida el token propio emitido por la aplicación.
        users.flush();
        entityManager.clear();
        var user = users.findByEmailAccess("client@example.test").orElseThrow();
        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
        assertThat(jwtService.validateToken(token).userId()).isEqualTo(user.getId());
        assertThat(clients.findByUser(user)).isPresent();
        assertThat(identities.findByProviderAndProviderSubject(AuthProvider.GOOGLE, "google-test-subject")
                .orElseThrow().getUser().getId()).isEqualTo(user.getId());
    }

    @Test
    void rejectsInvalidGoogleTokenWithoutCreatingAccounts() throws Exception {
        long initialCount = users.count();
        when(decoder.decode("invalid-token")).thenThrow(new JwtException("Synthetic invalid token"));
        mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"invalid-token\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(users.count()).isEqualTo(initialCount);
    }

    @Test
    void rejectsEmptyToken() throws Exception {
        mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idToken\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("errors.idToken").exists());
    }
}
