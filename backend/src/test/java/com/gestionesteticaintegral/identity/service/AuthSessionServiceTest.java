package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.shared.exception.UnauthorizedException;

@ExtendWith(MockitoExtension.class)
class AuthSessionServiceTest {

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthSessionService authSessionService;

    @Test
    void activeUserGetsTokenAndAccessIsRecorded() {
        User user = User.registerCustomer("ana@example.com", null);
        when(jwtService.generateToken(user)).thenReturn("token-de-prueba");
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authSessionService.start(user, true);

        assertEquals("token-de-prueba", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(3600L, response.expiresInSeconds());
        assertTrue(response.newAccount());
        assertNotNull(user.getLastAccessAt());
    }

    @Test
    void blockedUserCannotStartSession() {
        User user = User.registerCustomer("ana@example.com", null);
        user.changeStatus(UserStatus.BLOCKED);

        assertThrows(UnauthorizedException.class, () -> authSessionService.start(user, false));
        verify(jwtService, never()).generateToken(any());
    }
}
