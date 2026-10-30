package com.gestionesteticaintegral.identity.dto;

import java.util.Locale;

import com.gestionesteticaintegral.shared.validation.NotCommonPassword;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotBlank @Email @Size(max = 254) String email,
        @Pattern(regexp = "^\\+?[0-9]{8,15}$") @NotBlank String phone,
        @NotBlank @Size(min = 8, max = 72) @NotCommonPassword String password,
        @AssertTrue Boolean consentAccepted,
        @NotBlank String privacyPolicyVersion) {

    private static final int MIN_EMAIL_USER_LENGTH = 4;

    @AssertTrue(message = "La contraseña no puede contener tu email")
    public boolean isPasswordUnrelatedToEmail() {
        if (password == null || email == null) {
            return true;
        }
        String emailUser = email.split("@")[0].toLowerCase(Locale.ROOT);
        if (emailUser.length() < MIN_EMAIL_USER_LENGTH) {
            return true;
        }
        return !password.toLowerCase(Locale.ROOT).contains(emailUser);
    }
}
