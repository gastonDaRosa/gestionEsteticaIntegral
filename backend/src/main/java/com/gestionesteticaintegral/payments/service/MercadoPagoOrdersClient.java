package com.gestionesteticaintegral.payments.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;

/** Boundary to Mercado Pago's Checkout Pro Orders API. */
public interface MercadoPagoOrdersClient {
    record CreateOrder(UUID bookingId, UUID idempotencyKey, String serviceName,
            BigDecimal amount, Duration validity) { }

    record CreatedOrder(String id, String checkoutUrl) { }

    record OrderSnapshot(String id, String externalReference, String currency,
            BigDecimal totalAmount, BigDecimal totalPaidAmount,
            String status, String statusDetail, String sellerUserId,
            String applicationId) { }

    CreatedOrder create(CreateOrder command);

    OrderSnapshot get(String orderId);

    boolean isConfigured();
}
