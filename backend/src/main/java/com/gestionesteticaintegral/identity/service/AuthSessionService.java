package com.gestionesteticaintegral.identity.service;

import java.time.Instant;

import org.springframework.stereotype.Service;

import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.shared.exception.UnauthorizedException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthSessionService {
    private final JwtService jwtService;

    public AuthResponse start(User user, boolean newAccount) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException("La cuenta no está habilitada");
        }
        user.recordSuccessfulAccess(Instant.now());
        String accessToken = jwtService.generateToken(user);
        return new AuthResponse(accessToken, "Bearer", jwtService.getExpirationSeconds(), newAccount);
    }

}
