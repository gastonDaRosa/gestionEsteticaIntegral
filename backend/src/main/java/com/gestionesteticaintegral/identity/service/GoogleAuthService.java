package com.gestionesteticaintegral.identity.service;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.GoogleAuthRequest;
import com.gestionesteticaintegral.identity.exception.ConsentRequiredException;
import com.gestionesteticaintegral.identity.exception.EmailAlreadyRegisteredException;
import com.gestionesteticaintegral.identity.exception.InvalidGoogleTokenException;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GoogleAuthService {

    private final JwtDecoder googleIdTokenDecoder;
    private final UserRepository userRepository;
    private final RegistrationService registrationService;
    private final ClientRepository clientRepository;
    private final AccessIdentityRepository accessIdentityRepository;
    private final AuthSessionService authSessionService;

    @Transactional
    public AuthResponse authenticate(GoogleAuthRequest request) {
        Jwt idToken = decode(request.idToken());

        if (!Boolean.TRUE.equals(idToken.getClaimAsBoolean("email_verified"))) {
            throw new InvalidGoogleTokenException("El email de la cuenta de Google no está verificado");
        }

        String googleSubject = idToken.getSubject();
        String email = idToken.getClaimAsString("email").trim().toLowerCase(Locale.ROOT);

        // 1. Ya entró antes con Google
        Optional<AccessIdentity> identity = accessIdentityRepository
                .findByProviderAndProviderSubject(AuthProvider.GOOGLE, googleSubject);
        if (identity.isPresent()) {
            identity.get().recordUse(Instant.now());
            return authSessionService.start(identity.get().getUser(), false);
        }

        // 2. Ya tiene cuenta con ese email (registro con contraseña, o cargada por
        // Leniza): se vincula Google
        Optional<User> existingUser = userRepository.findByEmailAccess(email);
        if (existingUser.isPresent()) {
            User user = existingUser.get();
            if (accessIdentityRepository.existsByUserAndProvider(user, AuthProvider.LOCAL))
                throw EmailAlreadyRegisteredException.withPassword();

            if (accessIdentityRepository.existsByUserAndProvider(user, null))
                throw EmailAlreadyRegisteredException.withInvitation();
            // accessIdentityRepository.save(AccessIdentity.forGoogle(user, googleSubject));
            // if (clientRepository.findByUser(user).isEmpty() && user.getRole() ==
            // Role.CUSTOMER) {
            // clientRepository.save(new Client(user, firstNameFrom(idToken),
            // idToken.getClaimAsString("family_name"),
            // RegistrationSource.WEB));
            // }
            return authSessionService.start(user, false);
        }

        // 3. Cuenta nueva: requiere consentimiento (Ley 18.331)
        if (!Boolean.TRUE.equals(request.consentAccepted()) || request.privacyPolicyVersion() == null) {
            throw new ConsentRequiredException();
        }
        NewCustomerData customer = new NewCustomerData(email, null, firstNameFrom(idToken),
                idToken.getClaimAsString("family_name"), request.privacyPolicyVersion());
        User newUser = registrationService.registerWithGoogle(googleSubject, customer);
        return authSessionService.start(newUser, true);
    }

    private Jwt decode(String rawIdToken) {
        try {
            return googleIdTokenDecoder.decode(rawIdToken);
        } catch (JwtException exception) {
            throw new InvalidGoogleTokenException("El token de Google no es válido");
        }
    }

    private String firstNameFrom(Jwt idToken) {
        String givenName = idToken.getClaimAsString("given_name");
        if (givenName != null && !givenName.isBlank()) {
            return givenName;
        }
        String fullName = idToken.getClaimAsString("name");
        return fullName != null && !fullName.isBlank() ? fullName : "Cliente";
    }
}
