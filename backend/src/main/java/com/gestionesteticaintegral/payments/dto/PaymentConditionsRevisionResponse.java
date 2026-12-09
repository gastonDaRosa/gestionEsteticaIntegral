package com.gestionesteticaintegral.payments.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.gestionesteticaintegral.domain.PaymentConditionsRevision;

public record PaymentConditionsRevisionResponse(UUID id, UUID changedBy, LocalDateTime changedAt,
        long version, String snapshot, String changedByName) {
    public static PaymentConditionsRevisionResponse from(PaymentConditionsRevision item, String changedByName) {
        return new PaymentConditionsRevisionResponse(item.getId(), item.getChangedBy(), item.getChangedAt(),
                item.getVersion(), item.getSnapshot(), changedByName);
    }
}
