package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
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
import jakarta.validation.constraints.NotNull;

/** An approved payment whose expired booking slot is no longer available. */
@Entity
@Table(name = "late_payment_incidents")
public class LatePaymentIncident {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_late_payment_incidents_booking"))
    private Booking booking;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, unique = true,
            foreignKey = @ForeignKey(name = "fk_late_payment_incidents_payment"))
    private Payment payment;

    @NotNull
    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LatePaymentIncidentStatus status;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @NotNull
    @Column(name = "follow_up_due_at", nullable = false)
    private LocalDateTime followUpDueAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    protected LatePaymentIncident() { }

    public LatePaymentIncident(Payment payment, String reason, LocalDateTime createdAt,
            LocalDateTime slotReleasedAt) {
        this.payment = Objects.requireNonNull(payment, "Payment is required");
        if (payment.getBooking() == null || payment.getStatus() != PaymentStatus.APPROVED_BUT_BLOCKED)
            throw new IllegalArgumentException("Payment must be approved but blocked for a booking");
        if (reason == null || reason.isBlank() || reason.trim().length() > 500)
            throw new IllegalArgumentException("Incident reason is required");
        this.booking = payment.getBooking();
        this.reason = reason.trim();
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required");
        Objects.requireNonNull(slotReleasedAt, "Slot release time is required");
        if (slotReleasedAt.isAfter(createdAt))
            throw new IllegalArgumentException("Slot release cannot follow incident creation");
        this.followUpDueAt = slotReleasedAt.plusHours(72);
        this.status = createdAt.isBefore(followUpDueAt)
                ? LatePaymentIncidentStatus.OPEN : LatePaymentIncidentStatus.OVERDUE;
    }

    public void markOverdue(LocalDateTime now) {
        Objects.requireNonNull(now, "Current time is required");
        if (status != LatePaymentIncidentStatus.OPEN || now.isBefore(followUpDueAt))
            throw new IllegalStateException("Incident is not overdue");
        status = LatePaymentIncidentStatus.OVERDUE;
    }

    public void resolve(LocalDateTime resolvedAt) {
        if (status == LatePaymentIncidentStatus.RESOLVED)
            throw new IllegalStateException("Incident is already resolved");
        this.resolvedAt = Objects.requireNonNull(resolvedAt, "Resolution time is required");
        status = LatePaymentIncidentStatus.RESOLVED;
    }

    public UUID getId() { return id; }
    public Booking getBooking() { return booking; }
    public Payment getPayment() { return payment; }
    public String getReason() { return reason; }
    public LatePaymentIncidentStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getFollowUpDueAt() { return followUpDueAt; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
}
