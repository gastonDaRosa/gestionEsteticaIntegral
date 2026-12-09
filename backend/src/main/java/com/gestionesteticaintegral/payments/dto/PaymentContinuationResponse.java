package com.gestionesteticaintegral.payments.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import java.math.BigDecimal;
import com.gestionesteticaintegral.domain.*;

public record PaymentContinuationResponse(UUID id, UUID bookingId, String orderId, PaymentContinuationStatus status,
        BigDecimal amount, String currency, int attempts, LocalDateTime nextAttemptAt, String lastError) {
    public static PaymentContinuationResponse from(OnlinePaymentContinuation value) {
        var order = value.getOrder();
        return new PaymentContinuationResponse(value.getId(), order.getBooking().getId(), order.getExternalOrderId(),
                value.getStatus(), order.getAmount(), order.getCurrency(), value.getAttempts(), value.getNextAttemptAt(), value.getLastError());
    }
}
