package com.gestionesteticaintegral.identity.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.exception.ConsentRequiredException;
import com.gestionesteticaintegral.identity.exception.EmailAlreadyRegisteredException;
import com.gestionesteticaintegral.identity.service.EmailVerificationService;
import com.gestionesteticaintegral.identity.service.GoogleAuthService;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.identity.service.LocalAuthService;
import com.gestionesteticaintegral.identity.service.PasswordRecoveryService;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.config.SecurityConfig;
import com.gestionesteticaintegral.shared.exception.UnauthorizedException;

/**
 * Prueba la capa HTTP: rutas con el prefijo /api/v1, que /auth/** sea público,
 * los códigos de estado y el formato de los errores. Los services están simulados.
 */
@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    private static final String VALID_REGISTER = """
            { "firstName": "Ana", "lastName": "Pérez", "email": "ana.perez@example.com",
              "phone": "+59899123456", "password": "tulipan-rojo-2026",
              "consentAccepted": true, "privacyPolicyVersion": "1.0" }
            """;
    private static final String VALID_LOGIN = """
            { "email": "ana.perez@example.com", "password": "tulipan-rojo-2026" }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GoogleAuthService googleAuthService;
    @MockitoBean
    private LocalAuthService localAuthService;
    @MockitoBean
    private PasswordRecoveryService passwordRecoveryService;
    @MockitoBean
    private EmailVerificationService emailVerificationService;
    // SecurityConfig los necesita para JwtAuthenticationFilter
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserRepository userRepository;

    @Test
    void registerReturns201WithToken() throws Exception {
        when(localAuthService.register(any())).thenReturn(new AuthResponse("token", "Bearer", 3600, true));

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("token"))
                .andExpect(jsonPath("$.newAccount").value(true));
    }

    @Test
    void invalidRegisterReturns400WithoutCallingTheService() throws Exception {
        String withoutPhone = VALID_REGISTER.replace("\"+59899123456\"", "null");

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(withoutPhone))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(localAuthService);
    }

    @Test
    void duplicatedEmailReturns409WithCode() throws Exception {
        when(localAuthService.register(any())).thenThrow(EmailAlreadyRegisteredException.withGoogle());

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_USES_GOOGLE"));
    }

    @Test
    void googleReturns201ForNewAccountAnd200ForExistingOne() throws Exception {
        String body = "{ \"idToken\": \"abc\" }";

        when(googleAuthService.authenticate(any())).thenReturn(new AuthResponse("token", "Bearer", 3600, true));
        mockMvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        when(googleAuthService.authenticate(any())).thenReturn(new AuthResponse("token", "Bearer", 3600, false));
        mockMvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    @Test
    void googleWithoutConsentReturns422WithCode() throws Exception {
        when(googleAuthService.authenticate(any())).thenThrow(new ConsentRequiredException());

        mockMvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"idToken\": \"abc\" }"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));
    }

    @Test
    void validLoginReturns200WithToken() throws Exception {
        when(localAuthService.login(any())).thenReturn(new AuthResponse("token", "Bearer", 3600, false));

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(VALID_LOGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("token"));
    }

    @Test
    void badCredentialsReturn401WithGenericMessage() throws Exception {
        when(localAuthService.login(any())).thenThrow(new BadCredentialsException("bad"));

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(VALID_LOGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email o contraseña incorrectos"));
    }

    @Test
    void disabledAccountReturnsSame401WithoutRevealingItsState() throws Exception {
        when(localAuthService.login(any())).thenThrow(new DisabledException("disabled"));

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(VALID_LOGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email o contraseña incorrectos"));
    }

    @Test
    void loginWithoutPasswordReturns400WithoutCallingTheService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"email\": \"ana.perez@example.com\" }"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(localAuthService);
    }

    @Test
    void loginWithExpiredBearerIsNotBlockedByTheFilter() throws Exception {
        when(jwtService.validateToken(any())).thenThrow(new UnauthorizedException("La sesión no es válida o venció"));
        when(localAuthService.login(any())).thenReturn(new AuthResponse("token", "Bearer", 3600, false));

        mockMvc.perform(post("/api/v1/auth/login").header(HttpHeaders.AUTHORIZATION, "Bearer vencido")
                .contentType(MediaType.APPLICATION_JSON).content(VALID_LOGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("token"));
    }
}
