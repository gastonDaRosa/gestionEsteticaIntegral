package com.gestionesteticaintegral.payments.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus;

public record OnlinePaymentHistoryResponse(UUID bookingId, BigDecimal amount, String currency,
        LocalDateTime heldUntil, boolean canContinue, List<Attempt> attempts) {
    public record Attempt(UUID attemptId, OnlinePaymentAttemptStatus status, BigDecimal amount,
            String currency, String concept, LocalDateTime createdAt, String detail) { }
}
