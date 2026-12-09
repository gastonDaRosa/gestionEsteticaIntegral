package com.gestionesteticaintegral.identity.dto;

import jakarta.validation.constraints.NotBlank;

public record GoogleAuthRequest(@NotBlank String idToken, Boolean consentAccepted,
        String privacyPolicyVersion) {

}
