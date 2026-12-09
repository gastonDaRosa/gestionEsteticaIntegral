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

/** Purchase order, distinct from the voucher later issued to its holder. */
@Entity
@Table(name = "voucher_purchases")
public class VoucherPurchase {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buyer_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_voucher_purchases_buyer"))
    private Client buyer;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "voucher_type_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_voucher_purchases_type"))
    private VoucherType voucherType;

    @NotNull
    @Column(name = "purchased_at", nullable = false, updatable = false)
    private LocalDateTime purchasedAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "destination", nullable = false, length = 20)
    private VoucherDestination destination;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private VoucherPurchaseStatus status;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "agreed_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal agreedPrice;

    protected VoucherPurchase() { }

    public VoucherPurchase(Client buyer, VoucherType voucherType, VoucherDestination destination,
            BigDecimal agreedPrice, LocalDateTime purchasedAt) {
        this.buyer = Objects.requireNonNull(buyer, "Buyer is required");
        this.voucherType = Objects.requireNonNull(voucherType, "Voucher type is required");
        this.destination = Objects.requireNonNull(destination, "Destination is required");
        this.purchasedAt = Objects.requireNonNull(purchasedAt, "Purchase time is required");
        if (agreedPrice == null || agreedPrice.signum() < 0)
            throw new IllegalArgumentException("Agreed price cannot be negative");
        this.agreedPrice = agreedPrice;
        this.status = VoucherPurchaseStatus.PENDING_PAYMENT;
    }

    public void awaitTransferValidation() {
        requireStatus(VoucherPurchaseStatus.PENDING_PAYMENT);
        status = VoucherPurchaseStatus.PENDING_VALIDATION;
    }

    public void markPaid() {
        if (status != VoucherPurchaseStatus.PENDING_PAYMENT
                && status != VoucherPurchaseStatus.PENDING_VALIDATION)
            throw new IllegalStateException("Purchase is not pending payment");
        status = VoucherPurchaseStatus.PAID;
    }

    public void markIssued() {
        requireStatus(VoucherPurchaseStatus.PAID);
        status = VoucherPurchaseStatus.ISSUED;
    }

    public void cancel() {
        if (status == VoucherPurchaseStatus.ISSUED)
            throw new IllegalStateException("An issued voucher requires a separate resolution");
        status = VoucherPurchaseStatus.CANCELLED;
    }

    private void requireStatus(VoucherPurchaseStatus expected) {
        if (status != expected) throw new IllegalStateException("Unexpected purchase state: " + status);
    }

    public UUID getId() { return id; }
    public Client getBuyer() { return buyer; }
    public VoucherType getVoucherType() { return voucherType; }
    public LocalDateTime getPurchasedAt() { return purchasedAt; }
    public VoucherDestination getDestination() { return destination; }
    public VoucherPurchaseStatus getStatus() { return status; }
    public BigDecimal getAgreedPrice() { return agreedPrice; }
}
