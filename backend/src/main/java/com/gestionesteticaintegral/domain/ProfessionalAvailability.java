package com.gestionesteticaintegral.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** A recurring weekly working interval for one professional. */
@Entity
@Table(name = "professional_availabilities")
public class ProfessionalAvailability {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "professional_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_professional_availabilities_professional"))
    private Professional professional;

    // ISO-8601: Monday = 1, Sunday = 7. Stored as Integer, as in the MER.
    @Min(1)
    @Max(7)
    @Column(name = "weekday", nullable = false)
    private int weekday;

    @NotNull
    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @NotNull
    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @NotNull
    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_until")
    private LocalDate effectiveUntil;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    protected ProfessionalAvailability() {
        // Required by JPA.
    }

    public ProfessionalAvailability(Professional professional, DayOfWeek weekday,
            LocalTime startTime, LocalTime endTime, LocalDate effectiveFrom,
            LocalDate effectiveUntil) {
        this.professional = Objects.requireNonNull(professional, "Professional is required");
        updateSchedule(weekday, startTime, endTime, effectiveFrom, effectiveUntil);
        this.enabled = true;
    }

    public void updateSchedule(DayOfWeek weekday, LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil) {
        int nextWeekday = Objects.requireNonNull(weekday, "Weekday is required").getValue();
        LocalTime nextStart = Objects.requireNonNull(startTime, "Start time is required");
        LocalTime nextEnd = Objects.requireNonNull(endTime, "End time is required");
        LocalDate nextFrom = Objects.requireNonNull(effectiveFrom, "Effective from is required");
        if (!nextStart.isBefore(nextEnd)) {
            throw new IllegalArgumentException("Start time must be before end time");
        }
        if (effectiveUntil != null && effectiveUntil.isBefore(nextFrom)) {
            throw new IllegalArgumentException("Effective until cannot be before effective from");
        }

        this.weekday = nextWeekday;
        this.startTime = nextStart;
        this.endTime = nextEnd;
        this.effectiveFrom = nextFrom;
        this.effectiveUntil = effectiveUntil;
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

    public DayOfWeek getWeekday() {
        return DayOfWeek.of(weekday);
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public LocalDate getEffectiveUntil() {
        return effectiveUntil;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
