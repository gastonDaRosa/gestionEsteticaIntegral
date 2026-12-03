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

    /** Lo que se pide cobrar en un intento. {@link MercadoPagoOrderRequests} lo convierte en el cuerpo JSON. */
    record OrderRequest(UUID bookingId, String serviceName, BigDecimal amount, Duration validity,
            String itemDescription, String itemCode, Buyer buyer) { }

    /**
     * Creación de una orden: la clave y el cuerpo JSON exacto que se guardaron con el intento. Todos los
     * reintentos del intento envían los mismos dos valores.
     */
    record CreateOrder(UUID idempotencyKey, String requestBody) {
        @Override public String toString() { return "CreateOrder[idempotencyKey=" + idempotencyKey + "]"; }
    }

    record CreatedOrder(String id, String checkoutUrl) { }

    record OrderSnapshot(String id, String externalReference, String currency,
            BigDecimal totalAmount, BigDecimal totalPaidAmount,
            String status, String statusDetail, String sellerUserId,
            String applicationId) { }

    /** Respuesta al pedido de cancelación. Cualquier otro resultado lanza MercadoPagoCommunicationException. */
    enum CancelResult {
        /** Mercado Pago canceló la orden. */
        CANCELLED,
        /** Mercado Pago no la canceló (409 o 404): ya estaba cancelada, pagada o en proceso. */
        NOT_CANCELLED
    }

    /** POST /v1/orders con el cuerpo recibido, sin modificarlo. */
    CreatedOrder create(CreateOrder command);

    /** POST /v1/orders/{id}/cancel. Solo procede en created o action_required. */
    CancelResult cancel(String orderId, UUID idempotencyKey);

    OrderSnapshot get(String orderId);

    boolean isConfigured();
}
