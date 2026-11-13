package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
import java.util.UUID;
import jakarta.persistence.*;

/** Append-only audit, saved in the same transaction as the commercial policy. */
@Entity
@Table(name = "payment_conditions_revisions")
public class PaymentConditionsRevision {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "service_id", nullable = false, updatable = false)
    private UUID serviceId;
    @Column(name = "changed_by", updatable = false)
    private UUID changedBy;
    @Column(name = "changed_at", nullable = false, updatable = false)
    private LocalDateTime changedAt;
    @Column(nullable = false, updatable = false)
    private long version;
    @Column(nullable = false, length = 2000, updatable = false)
    private String snapshot;
    protected PaymentConditionsRevision() { }
    public PaymentConditionsRevision(TreatmentService service, UUID actor, LocalDateTime now) {
        serviceId = service.getId();
        changedBy = actor;
        changedAt = now;
        version = service.getVersion();
        snapshot = service.getPaymentConditions().snapshot(service.getCurrentPrice());
    }
    public UUID getId() { return id; }
    public UUID getChangedBy() { return changedBy; }
    public LocalDateTime getChangedAt() { return changedAt; }
    public long getVersion() { return version; }
    public String getSnapshot() { return snapshot; }
}
