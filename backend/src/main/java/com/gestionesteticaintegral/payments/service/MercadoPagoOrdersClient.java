package com.gestionesteticaintegral.payments.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Boundary to Mercado Pago's Checkout Pro Orders API. */
public interface MercadoPagoOrdersClient {
    /**
     * Datos del comprador que el sistema tiene. Solo se envían los que existen; sin email no se envía payer,
     * porque Mercado Pago lo exige cuando se informa el comprador.
     */
    record Buyer(String email, String firstName, String lastName, String identityDocument,
            OffsetDateTime registeredAt) { }

    record CreateOrder(UUID bookingId, UUID idempotencyKey, String serviceName,
            BigDecimal amount, Duration validity, String itemDescription, String itemCode, Buyer buyer) { }

    record CreatedOrder(String id, String checkoutUrl) { }

    record OrderSnapshot(String id, String externalReference, String currency,
            BigDecimal totalAmount, BigDecimal totalPaidAmount,
            String status, String statusDetail, String sellerUserId,
            String applicationId) { }

    CreatedOrder create(CreateOrder command);

    OrderSnapshot get(String orderId);

    boolean isConfigured();
}
