package com.gestionesteticaintegral.payments.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** Cuerpo JSON de POST /v1/orders: solo los datos que existen, con el formato del contrato publicado. */
class MercadoPagoOrderRequestsTest {

    static MercadoPagoOrderRequests requests(String returnBaseUrl) {
        return new MercadoPagoOrderRequests(JsonMapper.builder().build(), returnBaseUrl);
    }

    private static String body(MercadoPagoOrdersClient.Buyer buyer, String description, String code) {
        return requests("http://localhost:5173/").body(new MercadoPagoOrdersClient.OrderRequest(UUID.randomUUID(),
                "Limpieza facial", new BigDecimal("300.00"), Duration.ofMinutes(15), description, code, buyer));
    }

    @Test void sendsTheBuyerAndItemDataThatExist() {
        var registered = OffsetDateTime.of(2026, 3, 5, 9, 30, 0, 0, ZoneOffset.ofHours(-3));
        var body = body(new MercadoPagoOrdersClient.Buyer("ana@example.test", "Ana", "Pérez", "12345678", registered),
                "Seña – Limpieza facial", "service-1");
        assertThat(body).contains("\"description\":\"Seña – Limpieza facial\"", "\"external_code\":\"service-1\"",
                "\"payer\":{\"email\":\"ana@example.test\",\"first_name\":\"Ana\",\"last_name\":\"Pérez\",",
                "\"identification\":{\"type\":\"CI\",\"number\":\"12345678\"}",
                "\"additional_info\":{\"payer.registration_date\":\"2026-03-05T09:30:00.000-03:00\"}",
                "\"total_amount\":\"300.00\"", "\"unit_price\":\"300.00\"", "\"expiration_time\":\"PT15M\"",
                "\"success_url\":\"http://localhost:5173/reservas/");
        assertThat(body).doesNotContain("phone", "category_id", "statement_descriptor");
    }

    @Test void omitsOptionalBuyerDataThatDoesNotExist() {
        var body = body(new MercadoPagoOrdersClient.Buyer("ana@example.test", "Ana", null, null, null),
                "Pago total – Limpieza facial", "service-1");
        assertThat(body).contains("\"payer\":{\"email\":\"ana@example.test\",\"first_name\":\"Ana\"}");
        assertThat(body).doesNotContain("last_name", "identification", "additional_info");
    }

    @Test void withoutAnEmailDoesNotSendThePayer() {
        var body = body(new MercadoPagoOrdersClient.Buyer(null, "Ana", "Pérez", "12345678", null), null, null);
        assertThat(body).doesNotContain("payer", "identification", "description", "external_code");
        assertThat(body).contains("\"title\":\"Limpieza facial\"");
    }

    @Test void theSameRequestAlwaysProducesTheSameText() {
        var request = new MercadoPagoOrdersClient.OrderRequest(UUID.randomUUID(), "Facial", new BigDecimal("10"),
                Duration.ofMinutes(30), "Seña – Facial", "service-1",
                new MercadoPagoOrdersClient.Buyer("ana@example.test", "Ana", "Pérez", "1234567", null));
        assertThat(requests("http://localhost:5173").body(request)).isEqualTo(requests("http://localhost:5173").body(request));
    }

    @Test void rejectsAnAmountOrValidityThatCannotBeCharged() {
        assertThatThrownBy(() -> requests("http://localhost:5173").body(new MercadoPagoOrdersClient.OrderRequest(
                UUID.randomUUID(), "Facial", BigDecimal.ZERO, Duration.ofMinutes(30), null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> requests("http://localhost:5173").body(new MercadoPagoOrdersClient.OrderRequest(
                UUID.randomUUID(), "Facial", BigDecimal.TEN, Duration.ZERO, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
