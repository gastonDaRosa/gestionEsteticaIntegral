package com.gestionesteticaintegral.domain;

/**
 * Fixed access roles agreed for the application.
 *
 * The constant names match the role codes in the logical ER model.
 */
public enum Role {
    ADMIN,
    COLLABORATOR,
    CUSTOMER;

    public boolean canBeProfessional() {
        return this == ADMIN || this == COLLABORATOR;
    }
}
