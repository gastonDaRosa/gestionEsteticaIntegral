package com.gestionesteticaintegral.payments.service;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

/** The test or production token is supplied only to this backend process. */
@Component
public class HttpMercadoPagoOrdersClient implements MercadoPagoOrdersClient {
    /** Formato del ejemplo oficial de additional_info: 2020-01-15T00:00:00.000-03:00. */
    private static final DateTimeFormatter MP_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");

    private final RestClient http;
    private final String accessToken;
    private final String returnBaseUrl;

    public HttpMercadoPagoOrdersClient(
            @Value("${app.integrations.mercado-pago.api-base-url}") String apiBaseUrl,
            @Value("${app.integrations.mercado-pago.access-token}") String accessToken,
            @Value("${app.integrations.mercado-pago.return-base-url}") String returnBaseUrl) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().baseUrl(apiBaseUrl).requestFactory(requestFactory).build();
        this.accessToken = accessToken;
        this.returnBaseUrl = returnBaseUrl.replaceAll("/+$", "");
    }

    @Override
    public CreatedOrder create(CreateOrder command) {
        if (!isConfigured()) {
            throw new BusinessRuleException("MERCADO_PAGO_NOT_CONFIGURED",
                    "Mercado Pago no está configurado para recibir pagos");
        }
        if (command.amount() == null || command.amount().signum() <= 0
                || command.validity() == null || command.validity().isZero()
                || command.validity().isNegative()) {
            throw new IllegalArgumentException("A positive amount and validity are required");
        }
        String baseReturn = returnBaseUrl + "/reservas/" + command.bookingId() + "/pago/retorno/";
        var online = Map.of(
                "success_url", baseReturn + "aprobado",
                "failure_url", baseReturn + "rechazado",
                "pending_url", baseReturn + "pendiente",
                "auto_return", "all");
        var item = new LinkedHashMap<String, Object>();
        item.put("title", command.serviceName());
        putIfPresent(item, "description", command.itemDescription());
        putIfPresent(item, "external_code", command.itemCode());
        item.put("quantity", 1);
        item.put("unit_price", command.amount().setScale(2).toPlainString());
        var payload = new LinkedHashMap<String, Object>();
        payload.put("type", "online");
        payload.put("processing_mode", "manual");
        payload.put("capture_mode", "automatic");
        payload.put("total_amount", command.amount().setScale(2).toPlainString());
        payload.put("external_reference", command.bookingId().toString());
        payload.put("expiration_time", Duration.ofSeconds(Math.max(1, command.validity().toSeconds())).toString());
        payload.put("items", List.of(item));
        payload.put("config", Map.of("online", online));
        var buyer = command.buyer();
        if (buyer != null && buyer.email() != null && !buyer.email().isBlank()) {
            var payer = new LinkedHashMap<String, Object>();
            payer.put("email", buyer.email());
            putIfPresent(payer, "first_name", buyer.firstName());
            putIfPresent(payer, "last_name", buyer.lastName());
            // Tipo "CI" según el contrato publicado de Orders para Uruguay.
            if (buyer.identityDocument() != null)
                payer.put("identification", Map.of("type", "CI", "number", buyer.identityDocument()));
            payload.put("payer", payer);
        }
        if (buyer != null && buyer.registeredAt() != null)
            payload.put("additional_info", Map.of("payer.registration_date", MP_DATE_TIME.format(buyer.registeredAt())));
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = http.post().uri("/v1/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + accessToken)
                    .header("X-Idempotency-Key", command.idempotencyKey().toString())
                    .body(payload)
                    .retrieve().body(Map.class);
            if (response == null || !(response.get("id") instanceof String id)
                    || !(response.get("checkout_url") instanceof String checkoutUrl)
                    || id.isBlank() || !checkoutUrl.startsWith("https://")) {
                throw new MercadoPagoCommunicationException("Mercado Pago no devolvió una orden válida");
            }
            return new CreatedOrder(id, checkoutUrl);
        } catch (RestClientException exception) {
            throw new MercadoPagoCommunicationException(
                    "No fue posible iniciar el pago en Mercado Pago", exception);
        }
    }

    @Override
    public CancelResult cancel(String orderId, java.util.UUID idempotencyKey) {
        if (!isConfigured()) {
            throw new BusinessRuleException("MERCADO_PAGO_NOT_CONFIGURED",
                    "Mercado Pago no está configurado para cancelar órdenes");
        }
        if (orderId == null || !orderId.matches("[A-Za-z0-9_-]{1,150}") || idempotencyKey == null)
            throw new IllegalArgumentException("Invalid Mercado Pago order ID or idempotency key");
        try {
            int status = http.post().uri("/v1/orders/{id}/cancel", orderId)
                    .header("Authorization", "Bearer " + accessToken)
                    .header("X-Idempotency-Key", idempotencyKey.toString())
                    .exchange((request, response) -> response.getStatusCode().value());
            if (status >= 200 && status < 300) return CancelResult.CANCELLED;
            // 409 order_already_canceled / cannot_cancel_order y 404: el estado real se verifica con GET.
            if (status == 409 || status == 404) return CancelResult.NOT_CANCELLED;
            throw new MercadoPagoCommunicationException("Mercado Pago respondió " + status + " al cancelar la orden");
        } catch (RestClientException exception) {
            throw new MercadoPagoCommunicationException("No fue posible cancelar la orden en Mercado Pago", exception);
        }
    }

    @Override
    public OrderSnapshot get(String orderId) {
        if (!isConfigured()) {
            throw new BusinessRuleException("MERCADO_PAGO_NOT_CONFIGURED",
                    "Mercado Pago no está configurado para consultar pagos");
        }

        if (orderId == null || !orderId.matches("[A-Za-z0-9_-]{1,150}"))
            throw new IllegalArgumentException("Invalid Mercado Pago order ID");
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = http.get().uri("/v1/orders/{id}", orderId)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve().body(Map.class);
            if (response == null) throw new MercadoPagoCommunicationException("Mercado Pago no devolvió la orden");
            return new OrderSnapshot(text(response, "id"), text(response, "external_reference"),
                    text(response, "currency"), amount(response, "total_amount"),
                    amount(response, "total_paid_amount"), text(response, "status"),
                    text(response, "status_detail"), text(response, "user_id"),
                    nestedText(response, "integration_data", "application_id"));
        } catch (RestClientException | IllegalArgumentException exception) {
            throw new MercadoPagoCommunicationException("No fue posible verificar la orden en Mercado Pago", exception);
        }
    }

    @Override
    public boolean isConfigured() {
        return accessToken != null && !accessToken.isBlank();
    }

    private static void putIfPresent(Map<String, Object> target, String key, String value) {
        if (value != null && !value.isBlank()) target.put(key, value);
    }

    private static String text(Map<String, Object> response, String key) {
        Object value = response.get(key);
        return value == null ? null : value.toString();
    }

    private static BigDecimal amount(Map<String, Object> response, String key) {
        String value = text(response, key);
        return value == null ? null : new BigDecimal(value);
    }

    private static String nestedText(Map<String, Object> response, String objectKey, String valueKey) {
        Object nested = response.get(objectKey);
        if (!(nested instanceof Map<?, ?> values)) return null;
        Object value = values.get(valueKey);
        return value == null ? null : value.toString();
    }
}
