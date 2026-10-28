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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/** Administrative record of a refund or a same-service credit. */
@Entity
@Table(name = "payment_resolutions")
public class PaymentResolution {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_resolutions_payment"))
    private Payment payment;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private PaymentResolutionType type;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voucher_id", unique = true,
            foreignKey = @ForeignKey(name = "fk_payment_resolutions_voucher"))
    private Voucher voucher;

    @NotNull
    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @NotNull
    @Column(name = "resolved_at", nullable = false, updatable = false)
    private LocalDateTime resolvedAt;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "responsible_user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_resolutions_user"))
    private User responsibleUser;

    protected PaymentResolution() { }

    public PaymentResolution(Payment payment, PaymentResolutionType type,
            BigDecimal amount, Voucher voucher, String reason,
            LocalDateTime resolvedAt, User responsibleUser) {
        this.payment = Objects.requireNonNull(payment, "Payment is required");
        this.type = Objects.requireNonNull(type, "Resolution type is required");
        if (payment.getStatus() != PaymentStatus.APPROVED
                && payment.getStatus() != PaymentStatus.APPROVED_BUT_BLOCKED)
            throw new IllegalArgumentException("Only approved payments can be resolved");
        if (amount == null || amount.signum() <= 0
                || amount.compareTo(payment.getAmount()) != 0)
            throw new IllegalArgumentException("Resolution amount must equal the approved payment");
        if ((type == PaymentResolutionType.SAME_SERVICE_CREDIT) != (voucher != null))
            throw new IllegalArgumentException("A service credit requires a voucher; a refund cannot have one");
        if (voucher != null && voucher.getOrigin() != VoucherOrigin.COMPENSATION)
            throw new IllegalArgumentException("A service credit requires a compensation voucher");
        if (reason == null || reason.isBlank() || reason.trim().length() > 500)
            throw new IllegalArgumentException("Resolution reason is required");
        this.amount = amount;
        this.voucher = voucher;
        this.reason = reason.trim();
        this.resolvedAt = Objects.requireNonNull(resolvedAt, "Resolution time is required");
        this.responsibleUser = Objects.requireNonNull(responsibleUser, "Responsible user is required");
    }

    public UUID getId() { return id; }

    public Payment getPayment() { return payment; }
    public PaymentResolutionType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public Voucher getVoucher() { return voucher; }
    public String getReason() { return reason; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public User getResponsibleUser() { return responsibleUser; }
}
