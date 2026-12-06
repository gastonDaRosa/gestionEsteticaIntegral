package com.gestionesteticaintegral.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmailVerificationRequest(@NotBlank @Size(max = 100) String token) {

    @Override
    public String toString() {
        return "EmailVerificationRequest[token=REDACTED]";
    }
}
