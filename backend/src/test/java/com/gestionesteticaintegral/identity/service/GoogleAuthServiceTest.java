package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.GoogleAuthRequest;
import com.gestionesteticaintegral.identity.exception.ConsentRequiredException;
import com.gestionesteticaintegral.identity.exception.EmailAlreadyRegisteredException;
import com.gestionesteticaintegral.identity.exception.InvalidGoogleTokenException;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {

    private static final String RAW_TOKEN = "id-token-de-google";
    private static final String GOOGLE_SUB = "google-sub-123";

    @Mock
    private JwtDecoder googleIdTokenDecoder;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RegistrationService registrationService;
    @Mock
    private AccessIdentityRepository accessIdentityRepository;
    @Mock
    private AuthSessionService authSessionService;

    @InjectMocks
    private GoogleAuthService googleAuthService;

    private final AuthResponse okResponse = new AuthResponse("token", "Bearer", 3600, false);

    /** Simula el ID token ya verificado por Google (firma, emisor y audiencia los valida el decoder). */
    private void googleReturns(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue(RAW_TOKEN)
                .header("alg", "RS256")
                .subject(GOOGLE_SUB)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        claims.forEach(builder::claim);
        when(googleIdTokenDecoder.decode(RAW_TOKEN)).thenReturn(builder.build());
    }

    private void verifiedGoogleAccount() {
        googleReturns(Map.of("email", " Ana@Gmail.com ", "email_verified", true,
                "given_name", "Ana", "family_name", "Pérez"));
    }

    private static GoogleAuthRequest withoutConsent() {
        return new GoogleAuthRequest(RAW_TOKEN, null, null);
    }

    private static GoogleAuthRequest withConsent() {
        return new GoogleAuthRequest(RAW_TOKEN, true, "1.0");
    }

    @Test
    void invalidTokenIsRejected() {
        when(googleIdTokenDecoder.decode(RAW_TOKEN)).thenThrow(new BadJwtException("firma inválida"));

        assertThrows(InvalidGoogleTokenException.class, () -> googleAuthService.authenticate(withoutConsent()));
    }

    @Test
    void unverifiedGoogleEmailIsRejected() {
        googleReturns(Map.of("email", "ana@gmail.com", "email_verified", false));

        assertThrows(InvalidGoogleTokenException.class, () -> googleAuthService.authenticate(withoutConsent()));
    }

    @Test
    void case1ExistingGoogleAccessLogsIn() {
        verifiedGoogleAccount();
        User user = User.registerCustomer("ana@gmail.com", null);
        AccessIdentity identity = AccessIdentity.forGoogle(user, GOOGLE_SUB);
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.GOOGLE, GOOGLE_SUB))
                .thenReturn(Optional.of(identity));
        when(authSessionService.start(user, false)).thenReturn(okResponse);

        AuthResponse response = googleAuthService.authenticate(withoutConsent());

        assertSame(okResponse, response);
        assertNotNull(identity.getLastUsedAt());
        verify(registrationService, never()).registerWithGoogle(any(), any());
    }

    @Test
    void case2AccountWithPasswordIsNotLinked() {
        verifiedGoogleAccount();
        User existing = User.registerCustomer("ana@gmail.com", "+59899123456");
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.GOOGLE, GOOGLE_SUB))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.of(existing));
        when(accessIdentityRepository.existsByUserAndProvider(existing, AuthProvider.LOCAL)).thenReturn(true);

        EmailAlreadyRegisteredException exception = assertThrows(EmailAlreadyRegisteredException.class,
                () -> googleAuthService.authenticate(withConsent()));

        assertEquals("ACCOUNT_USES_PASSWORD", exception.getCode());
        verify(accessIdentityRepository, never()).save(any());
        verify(authSessionService, never()).start(any(), anyBoolean());
    }

    @Test
    void case2AccountCreatedBySalonWaitsForInvitation() {
        verifiedGoogleAccount();
        User existing = User.registerCustomer("ana@gmail.com", "+59899123456");
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.GOOGLE, GOOGLE_SUB))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.of(existing));
        when(accessIdentityRepository.existsByUserAndProvider(existing, AuthProvider.LOCAL)).thenReturn(false);

        EmailAlreadyRegisteredException exception = assertThrows(EmailAlreadyRegisteredException.class,
                () -> googleAuthService.authenticate(withConsent()));

        assertEquals("ACCOUNT_PENDING_INVITATION", exception.getCode());
        verify(accessIdentityRepository, never()).save(any());
        verify(registrationService, never()).registerWithGoogle(any(), any());
    }

    @Test
    void case3NewAccountWithoutConsentAsksForIt() {
        verifiedGoogleAccount();
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.GOOGLE, GOOGLE_SUB))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.empty());

        assertThrows(ConsentRequiredException.class, () -> googleAuthService.authenticate(withoutConsent()));
        verify(registrationService, never()).registerWithGoogle(any(), any());
    }

    @Test
    void case3NewAccountWithConsentIsCreated() {
        verifiedGoogleAccount();
        User newUser = User.registerCustomer("ana@gmail.com", null);
        AuthResponse created = new AuthResponse("token", "Bearer", 3600, true);
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.GOOGLE, GOOGLE_SUB))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.empty());
        when(registrationService.registerWithGoogle(eq(GOOGLE_SUB), any())).thenReturn(newUser);
        when(authSessionService.start(newUser, true)).thenReturn(created);

        AuthResponse response = googleAuthService.authenticate(withConsent());

        assertSame(created, response);
        ArgumentCaptor<NewCustomerData> customer = ArgumentCaptor.forClass(NewCustomerData.class);
        verify(registrationService).registerWithGoogle(eq(GOOGLE_SUB), customer.capture());
        assertEquals(new NewCustomerData("ana@gmail.com", null, "Ana", "Pérez", "1.0"), customer.getValue());
    }

    @Test
    void firstNameFallsBackToFullNameWhenGivenNameIsMissing() {
        googleReturns(Map.of("email", "ana@gmail.com", "email_verified", true, "name", "Ana Pérez"));
        when(accessIdentityRepository.findByProviderAndProviderSubject(AuthProvider.GOOGLE, GOOGLE_SUB))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmailAccess("ana@gmail.com")).thenReturn(Optional.empty());
        when(registrationService.registerWithGoogle(eq(GOOGLE_SUB), any()))
                .thenReturn(User.registerCustomer("ana@gmail.com", null));

        googleAuthService.authenticate(withConsent());

        ArgumentCaptor<NewCustomerData> customer = ArgumentCaptor.forClass(NewCustomerData.class);
        verify(registrationService).registerWithGoogle(eq(GOOGLE_SUB), customer.capture());
        assertEquals("Ana Pérez", customer.getValue().firstName());
    }
}
