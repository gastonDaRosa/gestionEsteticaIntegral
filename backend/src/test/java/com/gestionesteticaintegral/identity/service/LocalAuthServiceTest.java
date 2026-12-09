package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.LoginRequest;
import com.gestionesteticaintegral.identity.dto.RegisterRequest;
import com.gestionesteticaintegral.identity.exception.PhoneAlreadyRegisteredException;
import com.gestionesteticaintegral.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class LocalAuthServiceTest {

    @Mock
    private RegistrationService registrationService;
    @Mock
    private AuthSessionService authSessionService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserRepository userRepository;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private EmailVerificationService emailVerificationService;

    @InjectMocks
    private LocalAuthService localAuthService;

    private final RegisterRequest request = new RegisterRequest(" Ana ", "Pérez", " Ana@Gmail.com ",
            "+59899123456", "tulipan-rojo-2026", true, "1.0");
    private final LoginRequest loginRequest = new LoginRequest(" Ana@Gmail.com ", "tulipan-rojo-2026");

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
        verify(emailVerificationService).sendFor(user);
    }

    @Test
    void failedRegistrationDoesNotStartSession() {
        when(passwordEncoder.encode(any())).thenReturn("hash-bcrypt");
        when(registrationService.registerLocal(any(), any())).thenThrow(new PhoneAlreadyRegisteredException());

        assertThrows(PhoneAlreadyRegisteredException.class, () -> localAuthService.register(request));
        verify(authSessionService, never()).start(any(), anyBoolean());
        verify(emailVerificationService, never()).sendFor(any());
    }

    @Test
    void loginAuthenticatesNormalizedEmailAndStartsSession() {
        User user = User.registerCustomer("ana@gmail.com", "+59899123456");
        AuthResponse expected = new AuthResponse("token", "Bearer", 3600, false);
        // Ejecuta el bloque que el servicio pasa a la transacción.
        when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.of(user));
        when(authSessionService.start(user, false)).thenReturn(expected);

        AuthResponse response = localAuthService.login(loginRequest);

        assertSame(expected, response);
        verify(authenticationManager).authenticate(
                new UsernamePasswordAuthenticationToken("ana@gmail.com", "tulipan-rojo-2026"));
        verify(loginAttemptService).reset("ana@gmail.com");
    }

    @Test
    void badCredentialsPropagateWithoutStartingSession() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThrows(BadCredentialsException.class, () -> localAuthService.login(loginRequest));
        verifyNoInteractions(authSessionService, userRepository);
        verify(loginAttemptService).recordFailure("ana@gmail.com");
        verify(loginAttemptService, never()).reset(any());
    }

    @Test
    void blockedEmailIsRejectedWithoutCheckingPassword() {
        when(loginAttemptService.isBlocked("ana@gmail.com")).thenReturn(true);

        assertThrows(BadCredentialsException.class, () -> localAuthService.login(loginRequest));
        verifyNoInteractions(authenticationManager, authSessionService, userRepository);
        // Los intentos durante el bloqueo no lo extienden.
        verify(loginAttemptService, never()).recordFailure(any());
    }

    @Test
    void disabledAccountPropagatesWithoutStartingSession() {
        when(authenticationManager.authenticate(any())).thenThrow(new DisabledException("disabled"));

        assertThrows(DisabledException.class, () -> localAuthService.login(loginRequest));
        verifyNoInteractions(authSessionService, userRepository);
        verify(loginAttemptService, never()).recordFailure(any());
    }
}
