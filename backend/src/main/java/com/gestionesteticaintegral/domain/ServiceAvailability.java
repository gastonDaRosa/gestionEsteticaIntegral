package com.gestionesteticaintegral.domain;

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
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;

/** A dated booking window for one professional's treatment offering. */
@Entity
@Table(name = "service_availabilities")
public class ServiceAvailability {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "professional_service_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_service_availabilities_professional_service"))
    private ProfessionalService professionalService;

    @NotNull
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @NotNull
    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @Column(name = "exclusive_for_professional", nullable = false)
    private boolean exclusiveForProfessional;

    @Column(name = "published", nullable = false)
    private boolean published;

    protected ServiceAvailability() {
        // Required by JPA.
    }

    public ServiceAvailability(ProfessionalService professionalService, LocalDateTime startsAt,
            LocalDateTime endsAt, boolean exclusiveForProfessional) {
        this.professionalService = Objects.requireNonNull(professionalService,
                "Professional service is required");
        validateWindow(startsAt, endsAt);
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.exclusiveForProfessional = exclusiveForProfessional;
        this.published = false;
    }

    public void reschedule(LocalDateTime startsAt, LocalDateTime endsAt) {
        requireUnpublished();
        validateWindow(startsAt, endsAt);
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    public void changeExclusivity(boolean exclusiveForProfessional) {
        requireUnpublished();
        this.exclusiveForProfessional = exclusiveForProfessional;
    }

    /** The caller must check booking conflicts first; equipment arrangements are external. */
    public void publish() {
        if (!professionalService.isEnabled()
                || professionalService.getAvailabilityMode() != AvailabilityMode.SPECIFIC_WINDOWS) {
            throw new IllegalStateException("The offering must be enabled for specific windows");
        }
        this.published = true;
    }

    /** The caller must first resolve any bookings affected by withdrawing the window. */
    public void unpublish() {
        this.published = false;
    }

    private void requireUnpublished() {
        if (published) {
            throw new IllegalStateException("Unpublish the window before changing it");
        }
    }

    private static void validateWindow(LocalDateTime startsAt, LocalDateTime endsAt) {
        Objects.requireNonNull(startsAt, "Start time is required");
        Objects.requireNonNull(endsAt, "End time is required");
        if (!startsAt.isBefore(endsAt)) {
            throw new IllegalArgumentException("Start time must be before end time");
        }
    }

    public UUID getId() {
        return id;
    }

    public ProfessionalService getProfessionalService() {
        return professionalService;
    }

    public LocalDateTime getStartsAt() {
        return startsAt;
    }

    public LocalDateTime getEndsAt() {
        return endsAt;
    }

    public boolean isExclusiveForProfessional() {
        return exclusiveForProfessional;
    }

    public boolean isPublished() {
        return published;
    }
}
