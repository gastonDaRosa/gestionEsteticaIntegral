package com.gestionesteticaintegral.domain;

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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;

/** A treatment offered by a particular professional. */
@Entity
@Table(name = "professional_services", uniqueConstraints = @UniqueConstraint(
        name = "uk_professional_services_professional_service",
        columnNames = {"professional_id", "service_id"}))
public class ProfessionalService {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "professional_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_professional_services_professional"))
    private Professional professional;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_professional_services_service"))
    private TreatmentService treatmentService;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "availability_mode", nullable = false, length = 30)
    private AvailabilityMode availabilityMode;

    protected ProfessionalService() {
        // Required by JPA.
    }

    public ProfessionalService(Professional professional, TreatmentService treatmentService,
            AvailabilityMode availabilityMode) {
        this.professional = Objects.requireNonNull(professional, "Professional is required");
        this.treatmentService = Objects.requireNonNull(treatmentService, "Treatment service is required");
        this.availabilityMode = Objects.requireNonNull(availabilityMode, "Availability mode is required");
        this.enabled = true;
    }

    public void changeAvailabilityMode(AvailabilityMode availabilityMode) {
        this.availabilityMode = Objects.requireNonNull(availabilityMode, "Availability mode is required");
    }

    public void enable() {
        this.enabled = true;
    }

    public void disable() {
        this.enabled = false;
    }

    public UUID getId() {
        return id;
    }

    public Professional getProfessional() {
        return professional;
    }

    public TreatmentService getTreatmentService() {
        return treatmentService;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public AvailabilityMode getAvailabilityMode() {
        return availabilityMode;
    }
}
