package com.gestionesteticaintegral.domain;

import java.time.LocalDate;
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
import jakarta.validation.constraints.NotNull;

/** Voucher issued to one holder. Its lines freeze the treatment quantities. */
@Entity
@Table(name = "vouchers")
public class Voucher {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "voucher_type_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vouchers_type"))
    private VoucherType voucherType;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "holder_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_vouchers_holder"))
    private Client holder;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_id", unique = true,
            foreignKey = @ForeignKey(name = "fk_vouchers_purchase"))
    private VoucherPurchase purchase;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, length = 30)
    private VoucherOrigin origin;

    @NotNull
    @Column(name = "issued_at", nullable = false, updatable = false)
    private LocalDateTime issuedAt;

    @NotNull
    @Column(name = "expires_on", nullable = false, updatable = false)
    private LocalDate expiresOn;

    protected Voucher() { }

    private Voucher(VoucherType type, Client holder, VoucherPurchase purchase,
            VoucherOrigin origin, LocalDateTime issuedAt,
            int validityMonths) {
        this.voucherType = Objects.requireNonNull(type, "Voucher type is required");
        this.holder = Objects.requireNonNull(holder, "Holder is required");
        this.purchase = purchase;
        this.origin = Objects.requireNonNull(origin, "Origin is required");
        this.issuedAt = Objects.requireNonNull(issuedAt, "Issue time is required");
        if (validityMonths <= 0) throw new IllegalArgumentException("Validity must be positive");
        this.expiresOn = issuedAt.toLocalDate().plusMonths(validityMonths);
    }

    public static Voucher fromPurchase(VoucherPurchase purchase, Client holder,
            LocalDateTime issuedAt) {
        Objects.requireNonNull(purchase, "Purchase is required");
        if (purchase.getStatus() != VoucherPurchaseStatus.PAID)
            throw new IllegalStateException("A purchase must be paid before issue");
        if (purchase.getDestination() == VoucherDestination.PERSONAL
                && !sameClient(purchase.getBuyer(), holder))
            throw new IllegalArgumentException("A personal voucher belongs to its buyer");
        return new Voucher(purchase.getVoucherType(), holder, purchase,
                VoucherOrigin.WEB_PURCHASE, issuedAt,
                purchase.getVoucherType().getValidityMonths());
    }

    public static Voucher administrativelyIssued(VoucherType type, Client holder,
            LocalDateTime issuedAt) {
        return new Voucher(type, holder, null, VoucherOrigin.ADMINISTRATIVE,
                issuedAt, type.getValidityMonths());
    }

    /** Expiry for compensation must be agreed before this factory is called. */
    public static Voucher compensation(VoucherType type, Client holder,
            LocalDateTime issuedAt, int agreedValidityMonths) {
        return new Voucher(type, holder, null, VoucherOrigin.COMPENSATION,
                issuedAt, agreedValidityMonths);
    }

    public boolean isExpiredOn(LocalDate date) {
        return Objects.requireNonNull(date, "Date is required").isAfter(expiresOn);
    }

    private static boolean sameClient(Client first, Client second) {
        return first == second || first != null && second != null
                && first.getId() != null && first.getId().equals(second.getId());
    }

    public UUID getId() { return id; }
    public VoucherType getVoucherType() { return voucherType; }
    public Client getHolder() { return holder; }
    public VoucherPurchase getPurchase() { return purchase; }
    public VoucherOrigin getOrigin() { return origin; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public LocalDate getExpiresOn() { return expiresOn; }
}
