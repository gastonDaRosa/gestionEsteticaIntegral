package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
import java.util.UUID;
import jakarta.persistence.*;

@Entity
@Table(name = "online_payment_continuations")
public class OnlinePaymentContinuation {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true) private MercadoPagoOrder order;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private PaymentContinuationStatus status;
    @Column(nullable = false) private int attempts;
    @Column(name = "next_attempt_at", nullable = false) private LocalDateTime nextAttemptAt;
    @Column(name = "last_error", length = 500) private String lastError;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
    protected OnlinePaymentContinuation() { }
    public OnlinePaymentContinuation(MercadoPagoOrder order, LocalDateTime now) {
        this.order = order; status = PaymentContinuationStatus.PENDING; nextAttemptAt = now; createdAt = now;
    }
    public void complete(boolean confirmed) {
        status = confirmed ? PaymentContinuationStatus.CONFIRMED : PaymentContinuationStatus.REVIEW;
        attempts++; lastError = null;
    }
    public void failed(LocalDateTime now) {
        if (status != PaymentContinuationStatus.PENDING) return;
        attempts++; nextAttemptAt = now.plusSeconds(Math.min(300, 5L * attempts));
        lastError = "No se pudo completar la reserva. El pago aprobado se conserva y la tarea se reintentara.";
    }
    public UUID getId() { return id; }
    public MercadoPagoOrder getOrder() { return order; }
    public PaymentContinuationStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public LocalDateTime getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
}
