package com.gestionesteticaintegral.identity.dto;

import java.util.UUID;

import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.User;

public record ProfileResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String role,
        java.util.Set<User.Permission> permissions,
        boolean emailVerified) {
    public ProfileResponse(UUID id, String firstName, String lastName, String email, String role) {
        this(id, firstName, lastName, email, role, java.util.Set.of(), true);
    }

    public static ProfileResponse from(User user, Client client) {
        String firstName = client != null ? client.getFirstName() : user.getDisplayName();
        String lastName = client != null ? client.getLastName() : null;

        return new ProfileResponse(
                user.getId(),
                firstName,
                lastName,
                user.getEmailAccess(),
                user.getRole().name(), user.getPermissions(), user.isEmailVerified());
    }
}
