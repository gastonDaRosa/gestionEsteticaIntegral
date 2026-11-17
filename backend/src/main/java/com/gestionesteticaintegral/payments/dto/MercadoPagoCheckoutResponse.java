package com.gestionesteticaintegral.payments.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record MercadoPagoCheckoutResponse(UUID bookingId, String orderId, String checkoutUrl,
        BigDecimal amount, LocalDateTime heldUntil) { }
