package com.gestionesteticaintegral.identity.dto;

import com.gestionesteticaintegral.shared.validation.NotCommonPassword;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetRequest(
        @NotBlank @Size(max = 100) String token,
        @NotBlank @Size(min = 8, max = 72) @NotCommonPassword String password) {

    @Override
    public String toString() {
        return "PasswordResetRequest[credentials=REDACTED]";
    }
}
