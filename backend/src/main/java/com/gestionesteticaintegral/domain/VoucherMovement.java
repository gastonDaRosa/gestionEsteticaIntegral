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
import jakarta.validation.constraints.Positive;

/** Append-only event affecting a single treatment line of a voucher. */
@Entity
@Table(name = "voucher_movements")
public class VoucherMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "voucher_line_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_voucher_movements_line"))
    private VoucherLine voucherLine;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", foreignKey = @ForeignKey(name = "fk_voucher_movements_booking"))
    private Booking booking;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private VoucherMovementType type;

    @Positive
    @Column(name = "quantity", nullable = false)
    private int quantity;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected VoucherMovement() { }

    public VoucherMovement(VoucherLine voucherLine, Booking booking,
            VoucherMovementType type, int quantity, LocalDateTime createdAt) {
        this.voucherLine = Objects.requireNonNull(voucherLine, "Voucher line is required");
        this.type = Objects.requireNonNull(type, "Movement type is required");
        this.createdAt = Objects.requireNonNull(createdAt, "Movement time is required");
        if (quantity <= 0) throw new IllegalArgumentException("Movement quantity must be positive");
        if ((type == VoucherMovementType.RESERVE || type == VoucherMovementType.USE
                || type == VoucherMovementType.RELEASE) && booking == null)
            throw new IllegalArgumentException("A reservation movement needs a booking");
        if (booking != null && type == VoucherMovementType.RESERVE
                && (!sameEntity(booking.getClient().getId(),
                        voucherLine.getVoucher().getHolder().getId(),
                        booking.getClient(), voucherLine.getVoucher().getHolder())
                || !sameEntity(booking.getProfessionalService().getTreatmentService().getId(),
                        voucherLine.getTreatmentService().getId(),
                        booking.getProfessionalService().getTreatmentService(),
                        voucherLine.getTreatmentService())))
            throw new IllegalArgumentException("Voucher holder and treatment must match booking");
        this.booking = booking;
        this.quantity = quantity;
    }

    public UUID getId() { return id; }

    private static boolean sameEntity(UUID firstId, UUID secondId, Object first, Object second) {
        return first == second || firstId != null && firstId.equals(secondId);
    }
    public VoucherLine getVoucherLine() { return voucherLine; }
    public Booking getBooking() { return booking; }
    public VoucherMovementType getType() { return type; }
    public int getQuantity() { return quantity; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
