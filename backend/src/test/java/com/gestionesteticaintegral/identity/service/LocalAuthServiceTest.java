package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.RegisterRequest;
import com.gestionesteticaintegral.identity.exception.PhoneAlreadyRegisteredException;

@ExtendWith(MockitoExtension.class)
class LocalAuthServiceTest {

    @Mock
    private RegistrationService registrationService;
    @Mock
    private AuthSessionService authSessionService;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private LocalAuthService localAuthService;

    private final RegisterRequest request = new RegisterRequest(" Ana ", "Pérez", " Ana@Gmail.com ",
            "+59899123456", "tulipan-rojo-2026", true, "1.0");

    @Test
    void registerHashesPasswordAndStartsSessionAsNewAccount() {
        User user = User.registerCustomer("ana@gmail.com", "+59899123456");
        AuthResponse expected = new AuthResponse("token", "Bearer", 3600, true);
        when(passwordEncoder.encode("tulipan-rojo-2026")).thenReturn("hash-bcrypt");
        NewCustomerData normalized = new NewCustomerData("ana@gmail.com", "+59899123456", "Ana", "Pérez", "1.0");
        when(registrationService.registerLocal(normalized, "hash-bcrypt")).thenReturn(user);
        when(authSessionService.start(user, true)).thenReturn(expected);

        AuthResponse response = localAuthService.register(request);

        assertSame(expected, response);
        // El servicio de registro nunca recibe la contraseña en texto plano
        verify(registrationService, never()).registerLocal(any(), eq("tulipan-rojo-2026"));
    }

    @Test
    void failedRegistrationDoesNotStartSession() {
        when(passwordEncoder.encode(any())).thenReturn("hash-bcrypt");
        when(registrationService.registerLocal(any(), any())).thenThrow(new PhoneAlreadyRegisteredException());

        assertThrows(PhoneAlreadyRegisteredException.class, () -> localAuthService.register(request));
        verify(authSessionService, never()).start(any(), anyBoolean());
    }
}
