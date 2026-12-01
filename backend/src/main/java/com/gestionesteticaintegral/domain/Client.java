package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Customer profile. Contact details, role and account status belong to User.
 * A User may retain this profile after becoming a collaborator or administrator.
 */
@Entity
@Table(name = "clients")
public class Client {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true,
            foreignKey = @ForeignKey(name = "fk_clients_user"))
    private User user;

    @NotBlank
    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", length = 100)
    private String lastName;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "registration_source", nullable = false, length = 20)
    private RegistrationSource registrationSource;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Cédula opcional, solo con 7 u 8 números. */
    @Column(name = "identity_document", length = 8)
    private String identityDocument;

    protected Client() {
        // Required by JPA.
    }

    public Client(User user, String firstName, String lastName,
            RegistrationSource registrationSource) {
        this.user = Objects.requireNonNull(user, "User is required");
        this.registrationSource = Objects.requireNonNull(
                registrationSource, "Registration source is required");
        updateName(firstName, lastName);
    }

    public void updateName(String firstName, String lastName) {
        if (firstName == null || firstName.isBlank()) {
            throw new IllegalArgumentException("First name is required");
        }
        this.firstName = firstName.trim();
        this.lastName = lastName == null || lastName.isBlank() ? null : lastName.trim();
    }

    /** Recibe la cédula ya normalizada (7 u 8 números) o null para quitarla. */
    public void changeIdentityDocument(String digits) {
        if (digits != null && !digits.matches("[0-9]{7,8}")) {
            throw new IllegalArgumentException("Identity document must have 7 or 8 digits");
        }
        this.identityDocument = digits;
    }

    public String getIdentityDocument() {
        return identityDocument;
    }

    @PrePersist
    private void setCreationTime() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public RegistrationSource getRegistrationSource() {
        return registrationSource;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
