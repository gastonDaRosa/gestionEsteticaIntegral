package com.gestionesteticaintegral.identity.service;

import java.util.Optional;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.GoogleAuthRequest;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GoogleAuthService {

    private final JwtDecoder googleIdTokenDecoder;
    private final UserRepository userRepository;
    private final RegistrationService registrationService;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse authenticate(GoogleAuthRequest request) {
        Jwt idToken = decode(request.idToken());

        if (!Boolean.TRUE.equals(idToken.getClaimAsBoolean("email_verified"))) {
            throw new InvalidGoogleTokenException("El email de la cuenta de Google no está verificado");
        }

        String googleId = idToken.getSubject();
        String email = idToken.getClaimAsString("email");
        String fullName = idToken.getClaimAsString("name");

        Optional<User> existingUser = userRepository.findByGoogleId(googleId)
                .or(() -> userRepository.findByEmail(email));

        if (existingUser.isPresent()) {
            User user = existingUser.get();
            if (user.getGoogleId() == null) {
                user.setGoogleId(googleId);
            }
            return buildResponse(user, false);
        }

        // Ley 18.331: una cuenta nueva requiere consentimiento informado
        if (!Boolean.TRUE.equals(request.consentAccepted()) || request.privacyPolicyVersion() == null) {
            throw new ConsentRequiredException();
        }

        User newUser = registrationService.registerWithGoogle(
                googleId, email, fullName, request.privacyPolicyVersion());
        return buildResponse(newUser, true);
    }

    private Jwt decode(String rawIdToken) {
        try {
            return googleIdTokenDecoder.decode(rawIdToken);
        } catch (JwtException exception) {
            throw new InvalidGoogleTokenException("El token de Google no es válido");
        }
    }

    private AuthResponse buildResponse(User user, boolean newAccount) {
        String accessToken = jwtService.generateToken(user);
        return new AuthResponse(accessToken, "Bearer", jwtService.getExpirationSeconds(), newAccount);
    }
}
