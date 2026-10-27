package com.gestionesteticaintegral.identity.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        boolean newAccount) {
}
