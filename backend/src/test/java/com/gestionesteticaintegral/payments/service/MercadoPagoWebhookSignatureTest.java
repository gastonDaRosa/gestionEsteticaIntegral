package com.gestionesteticaintegral.payments.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

class MercadoPagoWebhookSignatureTest {
    private static final String SECRET = "local-test-secret";
    private static final Instant NOW = Instant.parse("2026-11-08T15:00:00Z");
    private static final String REQUEST_ID = "8d431c12-ec77-4492-a454-44e789082c07";
    private static final String ORDER_ID = "ORDTST123";
    private final MercadoPagoWebhookSignature verifier =
            new MercadoPagoWebhookSignature(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void verifiesValidSignatureAndRejectsChangedOrderOrRequest() throws Exception {
        String signature = sign(NOW.toEpochMilli());
        assertTrue(verifier.valid(signature, REQUEST_ID, ORDER_ID));
        assertFalse(verifier.valid(signature, REQUEST_ID, "ORDTST124"));
        assertFalse(verifier.valid(signature, "another-request", ORDER_ID));
        assertFalse(verifier.valid("ts=" + NOW.toEpochMilli() + ",v1=" + "0".repeat(64),
                REQUEST_ID, ORDER_ID));
    }

    @Test
    void verifiesSecondTimestampUsedByRealTestNotifications() throws Exception {
        assertTrue(verifier.valid(sign(NOW.getEpochSecond()), REQUEST_ID, ORDER_ID));
        assertFalse(verifier.valid(sign(NOW.minusSeconds(301).getEpochSecond()), REQUEST_ID, ORDER_ID));
    }

    @Test
    void verifiesLowercaseIdSignatureObservedInOrdersWebhook() throws Exception {
        String signature = signForOrder(NOW.getEpochSecond(), ORDER_ID.toLowerCase(java.util.Locale.ROOT));
        assertTrue(verifier.valid(signature, REQUEST_ID, ORDER_ID));
        assertFalse(verifier.valid(signature, REQUEST_ID, "ORDTST124"));
    }

    @Test
    void rejectsOldSignatureAndUnconfiguredSecret() throws Exception {
        assertFalse(verifier.valid(sign(NOW.minusSeconds(301).toEpochMilli()), REQUEST_ID, ORDER_ID));
        assertFalse(new MercadoPagoWebhookSignature("", Clock.fixed(NOW, ZoneOffset.UTC))
                .valid(sign(NOW.toEpochMilli()), REQUEST_ID, ORDER_ID));
    }

    private static String sign(long timestamp) throws Exception {
        return signForOrder(timestamp, ORDER_ID);
    }

    private static String signForOrder(long timestamp, String orderId) throws Exception {
        String manifest = "id:" + orderId + ";request-id:" + REQUEST_ID + ";ts:" + timestamp + ";";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "ts=" + timestamp + ",v1=" + HexFormat.of().formatHex(
                mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
    }
}
