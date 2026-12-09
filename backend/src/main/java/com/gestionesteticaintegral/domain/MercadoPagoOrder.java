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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;

/** Intento local persistente asociado a una Checkout Pro Order y al pago de su reserva. */
@Entity
@Table(name = "mercado_pago_orders", uniqueConstraints = {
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
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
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

    @Enumerated(EnumType.STRING)
    @Column(name = "attempt_status", nullable = false, length = 30)
    private OnlinePaymentAttemptStatus attemptStatus = OnlinePaymentAttemptStatus.PREPARING;

    @Column(name = "concept", nullable = false, updatable = false, length = 150)
    private String concept;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private LocalDateTime expiresAt;

    @Column(name = "status_detail", length = 500)
    private String statusDetail;

    @Column(name = "attempt_number", nullable = false, updatable = false)
    private int attemptNumber = 1;

    /**
     * Cuerpo JSON exacto de POST /v1/orders para este intento. Se fija una sola vez y se reutiliza en cada
     * reintento con la misma clave. Null solo en intentos anteriores a la V21. No se expone en respuestas.
     */
    @Column(name = "request_body", columnDefinition = "text")
    private String requestBody;

    /** Fija la solicitud del intento; no se puede reemplazar una ya fijada. */
    public void fixRequestBody(String body) {
        if (body == null || body.isBlank()) throw new IllegalArgumentException("A request body is required");
        if (requestBody != null) {
            if (!requestBody.equals(body)) throw new IllegalStateException("The attempt request is already fixed");
            return;
        }
        if (isReady()) throw new IllegalStateException("A linked attempt does not need a request body");
        requestBody = body;
    }

    public String getRequestBody() { return requestBody; }

    // Cancelación remota de una orden impaga (reserva vencida o cancelada). Se ejecuta después del commit.
    static final int MAX_CANCEL_ATTEMPTS = 10;

    @Column(name = "cancel_requested_at")
    private LocalDateTime cancelRequestedAt;

    @Column(name = "cancel_idempotency_key")
    private UUID cancelIdempotencyKey;

    @Column(name = "cancel_attempts", nullable = false)
    private int cancelAttempts;

    @Column(name = "cancel_next_attempt_at")
    private LocalDateTime cancelNextAttemptAt;

    @Column(name = "cancel_finished_at")
    private LocalDateTime cancelFinishedAt;

    @Column(name = "cancel_result", length = 30)
    private String cancelResult;

    @Column(name = "cancel_last_error", length = 500)
    private String cancelLastError;

    /**
     * Pide cancelar la orden remota si todavía puede estar impaga: tiene orden en Mercado Pago, el intento sigue
     * activo y no se pidió antes. La clave idempotente queda fija para todos los reintentos.
     */
    public boolean requestCancellation(LocalDateTime now) {
        if (!isReady() || !attemptStatus.isActive() || cancelRequestedAt != null) return false;
        cancelRequestedAt = Objects.requireNonNull(now);
        cancelIdempotencyKey = UUID.randomUUID();
        cancelNextAttemptAt = now;
        return true;
    }

    public boolean cancellationDue(LocalDateTime now) {
        return cancelRequestedAt != null && cancelFinishedAt == null && !cancelNextAttemptAt.isAfter(now);
    }

    /** Reserva el intento por un minuto para que otro proceso no lo repita mientras se llama a Mercado Pago. */
    public void claimCancellation(LocalDateTime now) {
        cancelAttempts++;
        cancelNextAttemptAt = now.plusMinutes(1);
    }

    public void finishCancellation(String result, LocalDateTime now) {
        if (cancelFinishedAt != null) return;
        cancelResult = result;
        cancelFinishedAt = now;
        cancelLastError = null;
    }

    /** Falla temporal: reintenta con espera creciente; tras el máximo queda registrada para revisión. */
    public void failCancellation(String error, LocalDateTime now) {
        if (cancelFinishedAt != null) return;
        cancelLastError = error;
        if (cancelAttempts >= MAX_CANCEL_ATTEMPTS) {
            cancelResult = "FAILED";
            cancelFinishedAt = now;
        } else {
            cancelNextAttemptAt = now.plusSeconds(Math.min(300, 15L * cancelAttempts));
        }
    }

    public LocalDateTime getCancelRequestedAt() { return cancelRequestedAt; }
    public UUID getCancelIdempotencyKey() { return cancelIdempotencyKey; }
    public int getCancelAttempts() { return cancelAttempts; }
    public LocalDateTime getCancelNextAttemptAt() { return cancelNextAttemptAt; }
    public LocalDateTime getCancelFinishedAt() { return cancelFinishedAt; }
    public String getCancelResult() { return cancelResult; }
    public String getCancelLastError() { return cancelLastError; }

    public void assignNumber(int number) {
        if (id != null || number < 1) throw new IllegalStateException("Invalid attempt sequence");
        attemptNumber = number;
    }
    public int getAttemptNumber() { return attemptNumber; }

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
        this.concept = booking.getProfessionalService().getTreatmentService().getName();
        this.expiresAt = Objects.requireNonNull(booking.getHeldUntil(), "Payment deadline is required");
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
        if (attemptStatus == OnlinePaymentAttemptStatus.PREPARING
                || attemptStatus == OnlinePaymentAttemptStatus.OUTCOME_UNKNOWN
                || attemptStatus == OnlinePaymentAttemptStatus.TECHNICAL_ERROR) {
            attemptStatus = OnlinePaymentAttemptStatus.CHECKOUT_READY;
            statusDetail = null;
        }
    }

    public void recordStatus(OnlinePaymentAttemptStatus next, String detail) {
        if (!attemptStatus.isActive()) return;
        attemptStatus = Objects.requireNonNull(next);
        statusDetail = detail;
    }

    public OnlinePaymentAttemptStatus getAttemptStatus() { return attemptStatus; }
    public String getConcept() { return concept; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public String getStatusDetail() { return statusDetail; }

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
