package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
import java.util.UUID;
import jakarta.persistence.*;

@Entity
@Table(name = "online_payment_notices", uniqueConstraints = @UniqueConstraint(columnNames = {"order_id", "event_type"}))
public class OnlinePaymentNotice {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false) private MercadoPagoOrder order;
    @Column(name = "event_type", nullable = false, length = 100) private String eventType;
    @Column(nullable = false) private boolean completed;
    @Column(nullable = false) private int attempts;
    @Column(name = "next_attempt_at", nullable = false) private LocalDateTime nextAttemptAt;
    @Column(name = "last_error", length = 500) private String lastError;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
    protected OnlinePaymentNotice() { }
    public OnlinePaymentNotice(MercadoPagoOrder order, String type, LocalDateTime now) {
        this.order = order; eventType = type; nextAttemptAt = now; createdAt = now;
    }
    public void complete() { completed = true; attempts++; lastError = null; }
    public void failed(LocalDateTime now) {
        if (completed) return;
        attempts++; nextAttemptAt = now.plusSeconds(Math.min(300, 5L * attempts));
        lastError = "No se pudo preparar el aviso. Se reintentara sin modificar el pago ni la reserva.";
    }
    public UUID getId() { return id; }
    public MercadoPagoOrder getOrder() { return order; }
    public String getEventType() { return eventType; }
    public boolean isCompleted() { return completed; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public LocalDateTime getNextAttemptAt() { return nextAttemptAt; }
}
