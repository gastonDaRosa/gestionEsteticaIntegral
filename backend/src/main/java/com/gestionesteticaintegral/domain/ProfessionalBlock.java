package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.time.LocalDateTime;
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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** An unavailable interval affecting one professional, regardless of service. */
@Entity
@Table(name = "professional_blocks")
public class ProfessionalBlock {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "professional_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_professional_blocks_professional"))
    private Professional professional;

    @NotNull
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @NotNull
    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @NotBlank
    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ProfessionalBlock() {
        // Required by JPA.
    }

    public ProfessionalBlock(Professional professional, LocalDateTime startsAt,
            LocalDateTime endsAt, String reason) {
        this.professional = Objects.requireNonNull(professional, "Professional is required");
        Objects.requireNonNull(startsAt, "Start time is required");
        Objects.requireNonNull(endsAt, "End time is required");
        if (!startsAt.isBefore(endsAt)) {
            throw new IllegalArgumentException("Start time must be before end time");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Block reason is required");
        }
        String normalizedReason = reason.trim();
        if (normalizedReason.length() > 500) {
            throw new IllegalArgumentException("Block reason cannot exceed 500 characters");
        }
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.reason = normalizedReason;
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

    public Professional getProfessional() {
        return professional;
    }

    public LocalDateTime getStartsAt() {
        return startsAt;
    }

    public LocalDateTime getEndsAt() {
        return endsAt;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
