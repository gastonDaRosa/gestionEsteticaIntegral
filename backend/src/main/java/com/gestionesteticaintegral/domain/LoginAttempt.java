package com.gestionesteticaintegral.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Fallos consecutivos de login local para un email (issue #98). Al llegar al
 * máximo se bloquea el email durante un tiempo y el contador vuelve a cero.
 */
@Entity
@Table(name = "login_attempts")
public class LoginAttempt {

    @Id
    @Column(name = "email", nullable = false, updatable = false, length = 254)
    private String email;

    @Column(name = "failed_count", nullable = false)
    private int failedCount;

    @Column(name = "last_failure_at", nullable = false)
    private Instant lastFailureAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    protected LoginAttempt() {
        // Required by JPA.
    }

    private LoginAttempt(String email, Instant now) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        this.email = email;
        this.lastFailureAt = Objects.requireNonNull(now, "Time is required");
    }

    /** Registro vacío, antes de contar el primer fallo. */
    public static LoginAttempt start(String email, Instant now) {
        return new LoginAttempt(email, now);
    }

    /**
     * Suma un fallo. Si se alcanza el máximo, bloquea hasta now + lockDuration
     * y reinicia el contador para que, al vencer el bloqueo, haya otros
     * maxFailures intentos.
     */
    public void registerFailure(Instant now, int maxFailures, Duration lockDuration) {
        if (maxFailures < 1) {
            throw new IllegalArgumentException("maxFailures must be at least 1");
        }
        failedCount++;
        lastFailureAt = Objects.requireNonNull(now, "Time is required");
        if (failedCount >= maxFailures) {
            lockedUntil = now.plus(lockDuration);
            failedCount = 0;
        }
    }

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public String getEmail() {
        return email;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public Instant getLastFailureAt() {
        return lastFailureAt;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }
}
