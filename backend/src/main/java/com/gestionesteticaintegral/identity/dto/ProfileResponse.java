package com.gestionesteticaintegral.identity.dto;

import java.util.UUID;

import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.User;

public record ProfileResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String role) {

    public static ProfileResponse from(User user, Client client) {
        String firstName = client != null ? client.getFirstName() : null;
        String lastName = client != null ? client.getLastName() : null;

        return new ProfileResponse(
                user.getId(),
                firstName,
                lastName,
                user.getEmailAccess(),
                user.getRole().name());
    }
}
