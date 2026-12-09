package com.gestionesteticaintegral.identity.service;

import java.util.Locale;

public record NewCustomerData(
        String email,
        String phone,
        String firstName,
        String lastName,
        String privacyPolicyVersion) {
    public NewCustomerData {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        phone = phone == null ? null : phone.trim();
        firstName = firstName == null ? null : firstName.trim();
        lastName = lastName == null ? null : lastName.trim();
        privacyPolicyVersion = privacyPolicyVersion == null ? null : privacyPolicyVersion.trim();
    }
}
