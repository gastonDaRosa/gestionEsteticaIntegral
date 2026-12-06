package com.gestionesteticaintegral.identity.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.dto.ProfileResponse;
import com.gestionesteticaintegral.identity.service.EmailVerificationService;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.identity.service.ProfileService;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.config.SecurityConfig;
import com.gestionesteticaintegral.shared.exception.UnauthorizedException;

/**
 * Prueba JwtAuthenticationFilter junto con /users/me: el token y el estado de la
 * cuenta deciden el acceso. Los services están simulados.
 */
@WebMvcTest(ProfileController.class)
@Import(SecurityConfig.class)
class ProfileControllerTest {

    private static final String ME = "/api/v1/users/me";
    private static final UUID USER_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProfileService profileService;
    @MockitoBean
    private EmailVerificationService emailVerificationService;
    // SecurityConfig los necesita para JwtAuthenticationFilter
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserRepository userRepository;

    private User givenValidTokenFor(UserStatus status) {
        User user = User.registerCustomer("ana@example.com", null);
        ReflectionTestUtils.setField(user, "id", USER_ID);
        user.changeStatus(status);
        when(jwtService.validateToken("token"))
                .thenReturn(new JwtService.AuthenticatedUser(USER_ID, Role.CUSTOMER));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void withoutAuthorizationReturns401() throws Exception {
        mockMvc.perform(get(ME))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(profileService);
    }

    @Test
    void invalidTokenReturns401() throws Exception {
        when(jwtService.validateToken(any())).thenThrow(new UnauthorizedException("La sesión no es válida o venció"));

        mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer vencido"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(profileService);
    }

    @Test
    void validTokenWithActiveUserReturnsProfile() throws Exception {
        givenValidTokenFor(UserStatus.ACTIVE);
        when(profileService.getProfile(USER_ID))
                .thenReturn(new ProfileResponse(USER_ID, "Ana", "Pérez", "ana@example.com", "CUSTOMER"));

        mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                .andExpect(jsonPath("$.firstName").value("Ana"))
                .andExpect(jsonPath("$.lastName").value("Pérez"))
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
        verify(profileService).getProfile(USER_ID);
    }

    @Test
    void validTokenWithBlockedUserReturns401() throws Exception {
        givenValidTokenFor(UserStatus.BLOCKED);

        mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer token"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(profileService);
    }
}
