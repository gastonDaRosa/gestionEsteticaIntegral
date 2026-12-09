package com.gestionesteticaintegral.payments.service;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

/**
 * Arma el cuerpo JSON de POST /v1/orders (Checkout Pro vía Orders) a partir de lo que se pide cobrar.
 *
 * <p>Se llama una sola vez por intento, al crearlo: el resultado se guarda con el intento y su clave
 * idempotente, y los reintentos envían ese mismo texto. Así, un cambio posterior en la ficha del cliente, en la
 * configuración de retorno o en este código no altera la solicitud de un intento ya creado. No hace E/S.
 */
@Component
public class MercadoPagoOrderRequests {
    /** Formato del ejemplo oficial de additional_info: 2020-01-15T00:00:00.000-03:00. */
    private static final DateTimeFormatter MP_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");

    private final ObjectMapper json;
    private final String returnBaseUrl;

    public MercadoPagoOrderRequests(ObjectMapper json,
            @Value("${app.integrations.mercado-pago.return-base-url}") String returnBaseUrl) {
        this.json = json;
        this.returnBaseUrl = returnBaseUrl.replaceAll("/+$", "");
    }

    public String body(MercadoPagoOrdersClient.OrderRequest request) {
        if (request.amount() == null || request.amount().signum() <= 0
                || request.validity() == null || request.validity().isZero()
                || request.validity().isNegative()) {
            throw new IllegalArgumentException("A positive amount and validity are required");
        }
        String baseReturn = returnBaseUrl + "/reservas/" + request.bookingId() + "/pago/retorno/";
        var online = new LinkedHashMap<String, Object>();
        online.put("success_url", baseReturn + "aprobado");
        online.put("failure_url", baseReturn + "rechazado");
        online.put("pending_url", baseReturn + "pendiente");
        online.put("auto_return", "all");
        var item = new LinkedHashMap<String, Object>();
        item.put("title", request.serviceName());
        putIfPresent(item, "description", request.itemDescription());
        putIfPresent(item, "external_code", request.itemCode());
        item.put("quantity", 1);
        item.put("unit_price", request.amount().setScale(2).toPlainString());
        var payload = new LinkedHashMap<String, Object>();
        payload.put("type", "online");
        payload.put("processing_mode", "manual");
        payload.put("capture_mode", "automatic");
        payload.put("total_amount", request.amount().setScale(2).toPlainString());
        payload.put("external_reference", request.bookingId().toString());
        payload.put("expiration_time", Duration.ofSeconds(Math.max(1, request.validity().toSeconds())).toString());
        payload.put("items", List.of(item));
        payload.put("config", Map.of("online", online));
        var buyer = request.buyer();
        if (buyer != null && buyer.email() != null && !buyer.email().isBlank()) {
            var payer = new LinkedHashMap<String, Object>();
            payer.put("email", buyer.email());
            putIfPresent(payer, "first_name", buyer.firstName());
            putIfPresent(payer, "last_name", buyer.lastName());
            // Tipo "CI" según el contrato publicado de Orders para Uruguay.
            if (buyer.identityDocument() != null) {
                var identification = new LinkedHashMap<String, Object>();
                identification.put("type", "CI");
                identification.put("number", buyer.identityDocument());
                payer.put("identification", identification);
            }
            payload.put("payer", payer);
        }
        if (buyer != null && buyer.registeredAt() != null)
            payload.put("additional_info", Map.of("payer.registration_date", MP_DATE_TIME.format(buyer.registeredAt())));
        return json.writeValueAsString(payload);
    }

    private static void putIfPresent(Map<String, Object> target, String key, String value) {
        if (value != null && !value.isBlank()) target.put(key, value);
    }
}
