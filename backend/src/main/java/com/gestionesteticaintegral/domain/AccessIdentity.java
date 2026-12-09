package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.Locale;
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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Web access method of a User account. A User may have several (LOCAL and
 * GOOGLE)
 * or none (customers registered only through WhatsApp).
 */
@Entity
@Table(name = "access_identities", uniqueConstraints = @UniqueConstraint(columnNames = { "provider",
        "provider_subject" }))
public class AccessIdentity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_access_identities_user"))
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20, updatable = false)
    private AuthProvider provider;

    /** LOCAL: normalized email. GOOGLE: the "sub" claim of the ID token. */
    @Column(name = "provider_subject", nullable = false, length = 254)
    private String providerSubject;

    /** BCrypt hash. Only for LOCAL. */
    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    protected AccessIdentity() {
        // Required by JPA.
    }

    private AccessIdentity(User user, AuthProvider provider, String providerSubject, String passwordHash) {
        this.user = Objects.requireNonNull(user, "User is required");
        this.provider = Objects.requireNonNull(provider, "Provider is required");
        if (providerSubject == null || providerSubject.isBlank()) {
            throw new IllegalArgumentException("Provider subject is required");
        }
        this.providerSubject = providerSubject.trim();
        this.passwordHash = passwordHash;
    }

    public static AccessIdentity forGoogle(User user, String googleSubject) {
        return new AccessIdentity(user, AuthProvider.GOOGLE, googleSubject, null);
    }

    /**
     * The caller must pass a hash produced by PasswordEncoder, never the plain
     * password.
     */
    public static AccessIdentity forLocal(User user, String email, String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("Password hash is required for LOCAL access");
        }
        return new AccessIdentity(user, AuthProvider.LOCAL, email.trim().toLowerCase(Locale.ROOT), passwordHash);
    }

    public void recordUse(Instant usedAt) {
        this.lastUsedAt = Objects.requireNonNull(usedAt, "Use time is required");
    }

    public void changePasswordHash(String passwordHash) {
        if (provider != AuthProvider.LOCAL) {
            throw new IllegalStateException("Only LOCAL access has a password");
        }
        this.passwordHash = Objects.requireNonNull(passwordHash, "Password hash is required");
    }

    public void changeLocalEmail(String email) {
        if (provider != AuthProvider.LOCAL) throw new IllegalStateException("Google identity cannot be edited");
        providerSubject = email.trim().toLowerCase(Locale.ROOT);
    }

    @PrePersist
    private void beforeInsert() {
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

    public AuthProvider getProvider() {
        return provider;
    }

    public String getProviderSubject() {
        return providerSubject;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }
}
