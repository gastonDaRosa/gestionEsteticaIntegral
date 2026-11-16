package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.Locale;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;

/** Stable local intent for a single Checkout Pro Order and its booking payment. */
@Entity
@Table(name = "mercado_pago_orders", uniqueConstraints = {
        @UniqueConstraint(name = "uk_mp_orders_booking", columnNames = "booking_id"),
        @UniqueConstraint(name = "uk_mp_orders_payment", columnNames = "payment_id"),
        @UniqueConstraint(name = "uk_mp_orders_idempotency", columnNames = "idempotency_key"),
        @UniqueConstraint(name = "uk_mp_orders_external", columnNames = "external_order_id")
})
public class MercadoPagoOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mp_orders_booking"))
    private Booking booking;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mp_orders_payment"))
    private Payment payment;

    @NotNull
    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private UUID idempotencyKey;

    @Column(name = "external_order_id", length = 150)
    private String externalOrderId;

    @Column(name = "checkout_url", length = 2048)
    private String checkoutUrl;

    @NotNull
    @Column(name = "external_reference", nullable = false, updatable = false, length = 64)
    private String externalReference;

    @NotNull
    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @NotNull
    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @NotNull
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected MercadoPagoOrder() { }

    public MercadoPagoOrder(Booking booking, Payment payment, UUID idempotencyKey,
            String currency, LocalDateTime createdAt) {
        this.booking = Objects.requireNonNull(booking, "Booking is required");
        this.payment = Objects.requireNonNull(payment, "Payment is required");
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "Idempotency key is required");
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required");
        if (booking.getId() == null || payment.getBooking() != booking
                || booking.getPaymentMethod() != PaymentMethod.MERCADO_PAGO
                || payment.getMethod() != PaymentMethod.MERCADO_PAGO
                || (payment.getPurpose() != PaymentPurpose.FULL && payment.getPurpose() != PaymentPurpose.DEPOSIT)
                || payment.getAmount() == null || booking.getRequestedPaymentAmount() == null
                || payment.getAmount().compareTo(booking.getRequestedPaymentAmount()) != 0
                || payment.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalArgumentException("Order requires one pending payment for the agreed booking amount");
        }
        String normalizedCurrency = Objects.requireNonNull(currency, "Currency is required")
                .trim().toUpperCase(Locale.ROOT);
        if (!normalizedCurrency.matches("[A-Z]{3}"))
            throw new IllegalArgumentException("Currency must use a three-letter ISO code");
        this.externalReference = booking.getId().toString();
        this.amount = payment.getAmount();
        this.currency = normalizedCurrency;
    }

    public void recordCheckout(String externalOrderId, String checkoutUrl) {
        if (isReady()) {
            if (!this.externalOrderId.equals(externalOrderId) || !this.checkoutUrl.equals(checkoutUrl))
                throw new IllegalStateException("A different order is already linked to this booking");
            return;
        }
        if (externalOrderId == null || externalOrderId.isBlank() || externalOrderId.length() > 150
                || checkoutUrl == null || checkoutUrl.isBlank() || checkoutUrl.length() > 2048) {
            throw new IllegalArgumentException("A valid order ID and checkout URL are required");
        }
        this.externalOrderId = externalOrderId;
        this.checkoutUrl = checkoutUrl;
    }

    public boolean isReady() { return externalOrderId != null && checkoutUrl != null; }
    public UUID getId() { return id; }
    public Booking getBooking() { return booking; }
    public Payment getPayment() { return payment; }
    public UUID getIdempotencyKey() { return idempotencyKey; }
    public String getExternalOrderId() { return externalOrderId; }
    public String getCheckoutUrl() { return checkoutUrl; }
    public String getExternalReference() { return externalReference; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
