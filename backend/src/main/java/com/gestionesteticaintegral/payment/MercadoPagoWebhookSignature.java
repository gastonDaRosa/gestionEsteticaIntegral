package com.gestionesteticaintegral.payment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Verifies the signed Orders webhook using the canonical Mercado Pago manifest. */
@Component
public class MercadoPagoWebhookSignature {
    private static final Duration MAX_AGE = Duration.ofMinutes(5);
    private final String secret;
    private final Clock clock;

    public MercadoPagoWebhookSignature(
            @Value("${app.integrations.mercado-pago.webhook-secret}") String secret,
            Clock agendaClock) {
        this.secret = secret;
        this.clock = agendaClock;
    }

    public boolean isConfigured() { return secret != null && !secret.isBlank(); }

    public boolean valid(String signature, String requestId, String dataId) {
        if (!isConfigured() || signature == null || requestId == null || requestId.isBlank()
                || dataId == null || dataId.isBlank()) return false;
        String timestamp = null;
        String suppliedHash = null;
        for (String part : signature.split(",")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("ts=")) timestamp = trimmed.substring(3);
            else if (trimmed.startsWith("v1=")) suppliedHash = trimmed.substring(3);
        }
        if (timestamp == null || suppliedHash == null || !timestamp.matches("[0-9]{10,16}")
                || !suppliedHash.matches("[a-fA-F0-9]{64}")) return false;
        try {
            Instant signedAt = Instant.ofEpochMilli(Long.parseLong(timestamp));
            if (Duration.between(signedAt, Instant.now(clock)).abs().compareTo(MAX_AGE) > 0)
                return false;
            String manifest = "id:" + dataId + ";request-id:" + requestId + ";ts:" + timestamp + ";";
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(expected, HexFormat.of().parseHex(suppliedHash));
        } catch (Exception ignored) {
            return false;
        }
    }
}
