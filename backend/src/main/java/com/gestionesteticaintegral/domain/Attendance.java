package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;

/** Explicit professional confirmation of an appointment's outcome. */
@Entity
@Table(name = "attendances")
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @OneToOne(optional = false)
    @JoinColumn(name = "booking_id", nullable = false, unique = true,
            foreignKey = @ForeignKey(name = "fk_attendances_booking"))
    private Booking booking;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 20)
    private AttendanceOutcome outcome;

    @NotNull
    @Column(name = "recorded_at", nullable = false, updatable = false)
    private LocalDateTime recordedAt;

    protected Attendance() {
        // Required by JPA.
    }

    public Attendance(Booking booking, AttendanceOutcome outcome, LocalDateTime recordedAt) {
        this.booking = Objects.requireNonNull(booking, "Booking is required");
        this.outcome = Objects.requireNonNull(outcome, "Outcome is required");
        this.recordedAt = Objects.requireNonNull(recordedAt, "Recording time is required");
        booking.recordOutcome(outcome);
    }

    public UUID getId() { return id; }
    public Booking getBooking() { return booking; }
    public AttendanceOutcome getOutcome() { return outcome; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
}
