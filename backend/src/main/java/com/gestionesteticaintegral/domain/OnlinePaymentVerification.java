package com.gestionesteticaintegral.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import jakarta.persistence.*;

/** Evidencia sin firmas, credenciales, datos de tarjetas ni el payload completo de la pasarela. */
@Entity
@Table(name = "online_payment_verifications")
public class OnlinePaymentVerification {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "order_id") private MercadoPagoOrder order;
    @Column(name = "external_order_id", length = 150) private String externalOrderId;
    @Column(nullable = false, length = 50) private String result;
    @Column(name = "remote_status", length = 50) private String remoteStatus;
    @Column(name = "remote_detail", length = 150) private String remoteDetail;
    @Column(name = "remote_amount", precision = 12, scale = 2) private BigDecimal remoteAmount;
    @Column(name = "remote_currency", length = 10) private String remoteCurrency;
    @Column(nullable = false, length = 500) private String detail;
    @Column(name = "review_required", nullable = false) private boolean reviewRequired;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
    protected OnlinePaymentVerification() { }
    public OnlinePaymentVerification(MercadoPagoOrder order, String externalId, String result,
            String status, String remoteDetail, BigDecimal amount, String currency,
            String detail, boolean review, LocalDateTime now) {
        this.order = order;
        externalOrderId = externalId != null && externalId.matches("[A-Za-z0-9_-]{1,150}") ? externalId : null;
        this.result = result; remoteStatus = bounded(status, 50); this.remoteDetail = bounded(remoteDetail, 150);
        // Un valor inválido o fuera de rango recibido de la pasarela no debe impedir registrar la discrepancia.
        remoteAmount = amount != null && amount.scale() <= 2 && amount.abs().compareTo(new BigDecimal("9999999999.99")) <= 0 ? amount : null;
        remoteCurrency = bounded(currency, 10); this.detail = detail; reviewRequired = review; createdAt = now;
    }
    private static String bounded(String text, int max) { return text == null ? null : text.substring(0, Math.min(max, text.length())); }
    public UUID getId() { return id; }
    public MercadoPagoOrder getOrder() { return order; }
    public String getExternalOrderId() { return externalOrderId; }
    public String getResult() { return result; }
    public String getRemoteStatus() { return remoteStatus; }
    public String getRemoteDetail() { return remoteDetail; }
    public BigDecimal getRemoteAmount() { return remoteAmount; }
    public String getRemoteCurrency() { return remoteCurrency; }
    public String getDetail() { return detail; }
    public boolean isReviewRequired() { return reviewRequired; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
