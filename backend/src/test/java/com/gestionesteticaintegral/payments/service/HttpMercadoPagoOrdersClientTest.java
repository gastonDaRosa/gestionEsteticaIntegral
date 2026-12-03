package com.gestionesteticaintegral.payments.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** Exercises the actual HTTP boundary without contacting Mercado Pago or using a real token. */
class HttpMercadoPagoOrdersClientTest {
    private HttpServer server;

    @AfterEach void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test void createsCheckoutProOrderAndReadsItsAuthoritativeState() throws Exception {
        var bookingId = UUID.randomUUID();
        var idempotencyKey = UUID.randomUUID();
        var requestBody = new AtomicReference<String>();
        var authorization = new AtomicReference<String>();
        var sentKey = new AtomicReference<String>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/orders", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            sentKey.set(exchange.getRequestHeaders().getFirst("X-Idempotency-Key"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 201, """
                    {"id":"ORDTST123","checkout_url":"https://www.mercadopago.com.uy/checkout/test"}
                    """);
        });
        server.createContext("/v1/orders/ORDTST123", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 200, """
                    {"id":"ORDTST123","external_reference":"%s","currency":"UYU",
                     "total_amount":"1250.00","total_paid_amount":"1250.00",
                     "status":"processed","status_detail":"accredited",
                     "user_id":"seller-test-123",
                     "integration_data":{"application_id":"application-test-456"}}
                    """.formatted(bookingId));
        });
        server.start();
        var client = new HttpMercadoPagoOrdersClient(
                "http://127.0.0.1:" + server.getAddress().getPort(),
                "synthetic-token");

        var body = MercadoPagoOrderRequestsTest.requests("http://localhost:5173").body(new MercadoPagoOrdersClient.OrderRequest(
                bookingId, "Tratamiento", new BigDecimal("1250.00"), Duration.ofSeconds(7199).plusMillis(500),
                "Pago total – Tratamiento", "service-1", null));
        var created = client.create(new MercadoPagoOrdersClient.CreateOrder(idempotencyKey, body));
        assertThat(created.id()).isEqualTo("ORDTST123");
        assertThat(created.checkoutUrl()).startsWith("https://www.mercadopago.com.uy/");
        assertThat(sentKey.get()).isEqualTo(idempotencyKey.toString());
        // El cliente HTTP envía el texto recibido sin rearmarlo.
        assertThat(requestBody.get()).isEqualTo(body);
        assertThat(requestBody.get()).contains("\"type\":\"online\"",
                "\"processing_mode\":\"manual\"", "\"capture_mode\":\"automatic\"",
                "\"total_amount\":\"1250.00\"", "\"external_reference\":\"" + bookingId + "\"",
                "\"expiration_time\":\"PT1H59M59S\"",
                "\"success_url\":\"http://localhost:5173/reservas/" + bookingId);

        var verified = client.get(created.id());
        assertThat(authorization.get()).isEqualTo("Bearer synthetic-token");
        assertThat(verified.externalReference()).isEqualTo(bookingId.toString());
        assertThat(verified.totalPaidAmount()).isEqualByComparingTo("1250.00");
        assertThat(verified.status()).isEqualTo("processed");
        assertThat(verified.sellerUserId()).isEqualTo("seller-test-123");
        assertThat(verified.applicationId()).isEqualTo("application-test-456");
    }

    @Test void cancelsWithTheIdempotencyKeyAndLeavesConflictsToTheStatusCheck() throws Exception {
        var path = new AtomicReference<String>();
        var key = new AtomicReference<String>();
        var answer = new java.util.concurrent.atomic.AtomicInteger(200);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/orders/ORDTST5/cancel", exchange -> {
            path.set(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            key.set(exchange.getRequestHeaders().getFirst("X-Idempotency-Key"));
            respond(exchange, answer.get(), "{\"status\":\"canceled\"}");
        });
        server.start();
        var client = new HttpMercadoPagoOrdersClient("http://127.0.0.1:" + server.getAddress().getPort(),
                "synthetic-token");
        var idempotencyKey = UUID.randomUUID();

        assertThat(client.cancel("ORDTST5", idempotencyKey)).isEqualTo(MercadoPagoOrdersClient.CancelResult.CANCELLED);
        assertThat(path.get()).isEqualTo("POST /v1/orders/ORDTST5/cancel");
        assertThat(key.get()).isEqualTo(idempotencyKey.toString());
        answer.set(409);
        assertThat(client.cancel("ORDTST5", idempotencyKey)).isEqualTo(MercadoPagoOrdersClient.CancelResult.NOT_CANCELLED);
        answer.set(404);
        assertThat(client.cancel("ORDTST5", idempotencyKey)).isEqualTo(MercadoPagoOrdersClient.CancelResult.NOT_CANCELLED);
        answer.set(500);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> client.cancel("ORDTST5", idempotencyKey))
                .isInstanceOf(MercadoPagoCommunicationException.class);
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange,
            int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
