package com.gestionesteticaintegral.domain;

import java.math.BigDecimal;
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
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.Check;

/** Movimiento de dinero asociado a una única reserva o compra de cuponera. */
@Entity
@Table(name = "payments")
@Check(constraints = "(booking_id IS NULL AND purchase_id IS NOT NULL) OR "
        + "(booking_id IS NOT NULL AND purchase_id IS NULL)")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", foreignKey = @ForeignKey(name = "fk_payments_booking"))
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_id", foreignKey = @ForeignKey(name = "fk_payments_purchase"))
    private VoucherPurchase purchase;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 30)
    private PaymentMethod method;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PaymentStatus status;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 15)
    private PaymentPurpose purpose;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "external_reference", length = 150)
    private String externalReference;

    @Column(name = "collected_at")
    private LocalDateTime collectedAt;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "status_reason", length = 500)
    private String statusReason;

    protected Payment() { }

    private Payment(Booking booking, VoucherPurchase purchase, PaymentMethod method,
            PaymentPurpose purpose, BigDecimal amount, LocalDateTime createdAt) {
        if ((booking == null) == (purchase == null))
            throw new IllegalArgumentException("Payment needs exactly one booking or purchase");
        this.method = Objects.requireNonNull(method, "Payment method is required");
        this.purpose = Objects.requireNonNull(purpose, "Payment purpose is required");
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required");
        if (amount == null || amount.signum() <= 0)
            throw new IllegalArgumentException("Payment amount must be positive");
        if (booking != null && method != booking.getPaymentMethod())
            throw new IllegalArgumentException("Booking balance and deposit must use its chosen method");
        if (purchase != null && purpose != PaymentPurpose.FULL)
            throw new IllegalArgumentException("Voucher purchases have a full payment");
        if (purchase != null && amount.compareTo(purchase.getAgreedPrice()) != 0)
            throw new IllegalArgumentException("Payment amount must match the agreed purchase price");
        if (booking != null) {
            BigDecimal expected = switch (purpose) {
                case FULL -> booking.getAgreedPrice();
                case DEPOSIT -> booking.getAgreedDeposit();
                case BALANCE -> booking.getAgreedPrice().subtract(booking.getAgreedDeposit());
            };
            if (amount.compareTo(expected) != 0)
                throw new IllegalArgumentException("Payment amount does not match the agreed booking amount");
        }
        this.booking = booking;
        this.purchase = purchase;
        this.amount = amount;
        this.status = method == PaymentMethod.CASH
                ? PaymentStatus.PENDING_COLLECTION : PaymentStatus.PENDING;
    }

    public static Payment forBooking(Booking booking, PaymentPurpose purpose,
            BigDecimal amount, LocalDateTime createdAt) {
        Objects.requireNonNull(booking, "Booking is required");
        return new Payment(booking, null, booking.getPaymentMethod(), purpose, amount, createdAt);
    }

    public static Payment forPurchase(VoucherPurchase purchase, PaymentMethod method,
            BigDecimal amount, LocalDateTime createdAt) {
        return new Payment(null, purchase, method, PaymentPurpose.FULL, amount, createdAt);
    }

    public void awaitTransferValidation() {
        if (method != PaymentMethod.BANK_TRANSFER || status != PaymentStatus.PENDING)
            throw new IllegalStateException("Payment is not a pending transfer");
        status = PaymentStatus.PENDING_VALIDATION;
    }

    public void approve(LocalDateTime collectedAt, String externalReference) {
        if (status != PaymentStatus.PENDING && status != PaymentStatus.PENDING_VALIDATION
                && status != PaymentStatus.PENDING_COLLECTION)
            throw new IllegalStateException("Payment cannot be approved from its current state");
        this.collectedAt = Objects.requireNonNull(collectedAt, "Collection time is required");
        this.externalReference = externalReference;
        status = PaymentStatus.APPROVED;
    }

    /** El horario no puede asignarse; el pago sigue aprobado y requiere resolución administrativa. */
    public void markApprovedButBlocked(String reason) {
        if (booking == null || booking.getStatus() != BookingStatus.EXPIRED
                && booking.getStatus() != BookingStatus.CANCELLED_BY_CLIENT
                && booking.getStatus() != BookingStatus.CANCELLED_BY_BUSINESS
                || status != PaymentStatus.APPROVED)
            throw new IllegalStateException("Only a late approved booking payment can be blocked");
        if (reason == null || reason.isBlank() || reason.trim().length() > 500)
            throw new IllegalArgumentException("A reason of at most 500 characters is required");
        this.statusReason = reason.trim();
        status = PaymentStatus.APPROVED_BUT_BLOCKED;
    }

    public void reject(String reason) {
        if (status != PaymentStatus.PENDING && status != PaymentStatus.PENDING_VALIDATION)
            throw new IllegalStateException("Only a pending payment can be rejected");
        if (reason == null || reason.isBlank() || reason.trim().length() > 500)
            throw new IllegalArgumentException("Rejection reason is required");
        statusReason = reason.trim();
        status = PaymentStatus.REJECTED;
    }

    public boolean isRefundable() {
        return status == PaymentStatus.APPROVED || status == PaymentStatus.APPROVED_BUT_BLOCKED;
    }

    public void markRefunded() {
        requireApprovedForResolution();
        status = PaymentStatus.REFUNDED;
    }

    public void markCompensated() {
        requireApprovedForResolution();
        status = PaymentStatus.COMPENSATED;
    }

    private void requireApprovedForResolution() {
        if (status != PaymentStatus.APPROVED && status != PaymentStatus.APPROVED_BUT_BLOCKED)
            throw new IllegalStateException("Payment must be approved before resolution");
    }

    @jakarta.validation.constraints.AssertTrue(message = "A payment must have exactly one target")
    public boolean isExactlyOneTarget() { return (booking == null) != (purchase == null); }

    public UUID getId() { return id; }
    public Booking getBooking() { return booking; }
    public VoucherPurchase getPurchase() { return purchase; }
    public PaymentMethod getMethod() { return method; }
    public PaymentStatus getStatus() { return status; }
    public PaymentPurpose getPurpose() { return purpose; }
    public BigDecimal getAmount() { return amount; }
    public String getExternalReference() { return externalReference; }
    public LocalDateTime getCollectedAt() { return collectedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getStatusReason() { return statusReason; }
}
