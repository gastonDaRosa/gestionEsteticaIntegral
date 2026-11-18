package com.gestionesteticaintegral.payments.dto;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.UUID;
import com.gestionesteticaintegral.domain.OnlinePaymentVerification;

public record PaymentVerificationResponse(UUID id, UUID bookingId, String orderId, String result,
        String remoteStatus, String remoteDetail, BigDecimal amount, String currency, String detail,
        boolean reviewRequired, LocalDateTime createdAt) {
    public static PaymentVerificationResponse from(OnlinePaymentVerification value) {
        return new PaymentVerificationResponse(value.getId(), value.getOrder() == null ? null : value.getOrder().getBooking().getId(),
                value.getExternalOrderId(), value.getResult(), value.getRemoteStatus(), value.getRemoteDetail(),
                value.getRemoteAmount(), value.getRemoteCurrency(), value.getDetail(), value.isReviewRequired(), value.getCreatedAt());
    }
}
