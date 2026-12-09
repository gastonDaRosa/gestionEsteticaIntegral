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

/** Weekly window for one professional's treatment offering, within an effective date range. */
@Entity
@Table(name = "recurring_service_availabilities")
public class RecurringServiceAvailability {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "professional_service_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_recurring_service_availabilities_offering"))
    private ProfessionalService professionalService;

    @Min(1)
    @Max(7)
    @Column(name = "weekday", nullable = false)
    private int weekday;

    /** Null means every week; 1-5 means that occurrence of the weekday each month. */
    @Min(1)
    @Max(5)
    @Column(name = "week_of_month")
    private Integer weekOfMonth;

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

    @Column(name = "exclusive_for_professional", nullable = false)
    private boolean exclusiveForProfessional;

    @Column(name = "published", nullable = false)
    private boolean published;

    protected RecurringServiceAvailability() {
        // Required by JPA.
    }

    public RecurringServiceAvailability(ProfessionalService professionalService, DayOfWeek weekday,
            LocalTime startTime, LocalTime endTime, LocalDate effectiveFrom,
            LocalDate effectiveUntil, boolean exclusiveForProfessional) {
        this(professionalService, weekday, null, startTime, endTime, effectiveFrom,
                effectiveUntil, exclusiveForProfessional);
    }

    public RecurringServiceAvailability(ProfessionalService professionalService, DayOfWeek weekday,
            Integer weekOfMonth, LocalTime startTime, LocalTime endTime, LocalDate effectiveFrom,
            LocalDate effectiveUntil, boolean exclusiveForProfessional) {
        this.professionalService = Objects.requireNonNull(professionalService, "Professional service is required");
        changeRule(weekday, weekOfMonth, startTime, endTime, effectiveFrom,
                effectiveUntil, exclusiveForProfessional);
    }

    public void changeRule(DayOfWeek weekday, LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil, boolean exclusiveForProfessional) {
        changeRule(weekday, null, startTime, endTime, effectiveFrom, effectiveUntil,
                exclusiveForProfessional);
    }

    public void changeRule(DayOfWeek weekday, Integer weekOfMonth, LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil, boolean exclusiveForProfessional) {
        if (published) throw new IllegalStateException("Unpublish the rule before changing it");
        if (weekOfMonth != null && (weekOfMonth < 1 || weekOfMonth > 5))
            throw new IllegalArgumentException("Week of month must be between 1 and 5");
        var nextStart = Objects.requireNonNull(startTime, "Start time is required");
        var nextEnd = Objects.requireNonNull(endTime, "End time is required");
        var nextFrom = Objects.requireNonNull(effectiveFrom, "Effective from is required");
        if (!nextStart.isBefore(nextEnd))
            throw new IllegalArgumentException("Start time must be before end time");
        if (effectiveUntil != null && effectiveUntil.isBefore(nextFrom))
            throw new IllegalArgumentException("Effective until cannot be before effective from");
        this.weekday = Objects.requireNonNull(weekday, "Weekday is required").getValue();
        this.weekOfMonth = weekOfMonth;
        this.startTime = nextStart;
        this.endTime = nextEnd;
        this.effectiveFrom = nextFrom;
        this.effectiveUntil = effectiveUntil;
        this.exclusiveForProfessional = exclusiveForProfessional;
    }

    /** Publishing is independent of equipment arrangements managed outside the application. */
    public void publish() {
        if (!professionalService.isEnabled()
                || professionalService.getAvailabilityMode() != AvailabilityMode.SPECIFIC_WINDOWS)
            throw new IllegalStateException("The offering must be enabled for specific windows");
        this.published = true;
    }

    /** Existing bookings must be resolved before withdrawing a published rule. */
    public void unpublish() {
        this.published = false;
    }

    public UUID getId() { return id; }
    public ProfessionalService getProfessionalService() { return professionalService; }
    public DayOfWeek getWeekday() { return DayOfWeek.of(weekday); }
    public Integer getWeekOfMonth() { return weekOfMonth; }
    public boolean occursOn(LocalDate date) {
        return date.getDayOfWeek().getValue() == weekday
                && !date.isBefore(effectiveFrom)
                && (effectiveUntil == null || !date.isAfter(effectiveUntil))
                && (weekOfMonth == null || (date.getDayOfMonth() - 1) / 7 + 1 == weekOfMonth);
    }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public LocalDate getEffectiveUntil() { return effectiveUntil; }
    public boolean isExclusiveForProfessional() { return exclusiveForProfessional; }
    public boolean isPublished() { return published; }
}
