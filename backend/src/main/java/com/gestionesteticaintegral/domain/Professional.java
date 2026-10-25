package com.gestionesteticaintegral.domain;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Professional profile for an ADMIN or COLLABORATOR account.
 * The same User may also have a Client profile and keep its treatment history.
 * Contact details and account status belong to User.
 */
@Entity
@Table(name = "professionals")
public class Professional {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true,
            foreignKey = @ForeignKey(name = "fk_professionals_user"))
    private User user;

    @NotBlank
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    protected Professional() {
        // Required by JPA.
    }

    public Professional(User user, String name) {
        this.user = Objects.requireNonNull(user, "User is required");
        if (!user.getRole().canBeProfessional()) {
            throw new IllegalArgumentException(
                    "Professional requires an ADMIN or COLLABORATOR account");
        }
        updateName(name);
    }

    public void updateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Professional name is required");
        }
        this.name = name.trim();
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }
}
