package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;

/**
 * Account shared by customers and staff.
 *
 * Client and Professional own their business profiles and reference this
 * account.
 * An account may have both profiles. AccessIdentity owns web credentials when
 * web access is enabled.
 */
@Entity
@Table(name = "users")
public class User {
    public enum Permission { MANAGE_SERVICES, MANAGE_AGENDA }

    @jakarta.persistence.ElementCollection(fetch = jakarta.persistence.FetchType.EAGER)
    @jakarta.persistence.CollectionTable(name = "user_permissions", joinColumns = @jakarta.persistence.JoinColumn(name = "user_id"),
            foreignKey = @jakarta.persistence.ForeignKey(name = "fk_user_permissions_user"))
    @Enumerated(EnumType.STRING)
    @Column(name = "permission", nullable = false)
    private java.util.Set<Permission> permissions = new java.util.HashSet<>();

    @Column(name = "display_name", length = 200)
    private String displayName;

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String name) { displayName = name; }
    public java.util.Set<Permission> getPermissions() { return java.util.Set.copyOf(permissions); }
    public void setPermissions(java.util.Set<Permission> next) {
        permissions.clear();
        if (role == Role.COLLABORATOR) permissions.addAll(next);
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @Email
    @Column(name = "email_access", unique = true, length = 254)
    private String emailAccess;

    @Column(name = "phone", unique = true, length = 32)
    private String phone;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_access_at")
    private Instant lastAccessAt;

    /** Cuándo se comprobó que la persona recibe mails en emailAccess. Null = sin verificar. */
    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    protected User() {
        // Required by JPA.
    }

    private User(String emailAccess, String phone, Role role) {
        this.emailAccess = normalizeEmail(emailAccess);
        this.phone = normalizePhone(phone);
        requireContact(this.emailAccess, this.phone);
        this.role = Objects.requireNonNull(role, "Role is required");
        this.status = UserStatus.ACTIVE;
    }

    /** Public registration always starts with the CUSTOMER role. */
    public static User registerCustomer(String emailAccess, String phone) {
        return new User(emailAccess, phone, Role.CUSTOMER);
    }

    /** The caller must verify that an administrator authorized staff creation. */
    public static User createAdministrativeUser(String emailAccess, String phone, Role role) {
        if (role == null || !role.canBeProfessional()) {
            throw new IllegalArgumentException("Administrative creation requires ADMIN or COLLABORATOR");
        }
        return new User(emailAccess, phone, role);
    }

    /**
     * Changes access role without creating a Professional profile.
     * Existing business profiles and history are retained.
     */
    public void changeRole(Role role) {
        this.role = Objects.requireNonNull(role, "Role is required");
        if (role != Role.COLLABORATOR) permissions.clear();
    }

    public void updateContact(String emailAccess, String phone) {
        String nextEmail = normalizeEmail(emailAccess);
        String nextPhone = normalizePhone(phone);
        requireContact(nextEmail, nextPhone);
        if (!Objects.equals(this.emailAccess, nextEmail)) emailVerifiedAt = null;   // el correo nuevo no está verificado
        this.emailAccess = nextEmail;
        this.phone = nextPhone;
    }

    public void changeStatus(UserStatus status) {
        this.status = Objects.requireNonNull(status, "Status is required");
    }

    /** Marca el correo actual como verificado. Si ya lo estaba, conserva la fecha original. */
    public void markEmailVerified(Instant verifiedAt) {
        if (emailAccess != null && emailVerifiedAt == null)
            emailVerifiedAt = Objects.requireNonNull(verifiedAt, "Verification time is required");
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public void recordSuccessfulAccess(Instant accessedAt) {
        this.lastAccessAt = Objects.requireNonNull(accessedAt, "Access time is required");
    }

    @PrePersist
    private void beforeInsert() {
        validateState();
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    @PreUpdate
    private void beforeUpdate() {
        validateState();
    }

    private void validateState() {
        Objects.requireNonNull(role, "Role is required");
        Objects.requireNonNull(status, "Status is required");
        requireContact(emailAccess, phone);
    }

    private static void requireContact(String email, String phone) {
        if (email == null && phone == null) {
            throw new IllegalArgumentException("Email or phone is required");
        }
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.trim();
    }

    public UUID getId() {
        return id;
    }

    public Role getRole() {
        return role;
    }

    public String getEmailAccess() {
        return emailAccess;
    }

    public String getPhone() {
        return phone;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastAccessAt() {
        return lastAccessAt;
    }
}
