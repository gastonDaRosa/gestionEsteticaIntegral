package com.gestionesteticaintegral.domain;

public enum OnlinePaymentAttemptStatus {
    PREPARING, CHECKOUT_READY, PROCESSING, OUTCOME_UNKNOWN, TECHNICAL_ERROR,
    APPROVED, REJECTED, CANCELLED;

    public boolean isActive() {
        return this != APPROVED && this != REJECTED && this != CANCELLED;
    }
}
