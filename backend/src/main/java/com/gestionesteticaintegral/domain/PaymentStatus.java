package com.gestionesteticaintegral.domain;

public enum PaymentStatus {
    PENDING,
    PENDING_VALIDATION,
    PENDING_COLLECTION,
    APPROVED,
    APPROVED_BUT_BLOCKED,
    REJECTED,
    REFUNDED,
    COMPENSATED
}
