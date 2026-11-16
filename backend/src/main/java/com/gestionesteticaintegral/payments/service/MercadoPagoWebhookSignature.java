package com.gestionesteticaintegral.payments.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Verifies the signed Orders webhook using the canonical Mercado Pago manifest. */
@Component
public class MercadoPagoWebhookSignature {
    private static final Logger LOG = LoggerFactory.getLogger(MercadoPagoWebhookSignature.class);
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
                || dataId == null || dataId.isBlank()) {
            LOG.debug("Mercado Pago webhook signature rejected: configured={}, signature_present={}, request_id_present={}, data_id_present={}",
                    isConfigured(), signature != null, requestId != null && !requestId.isBlank(),
                    dataId != null && !dataId.isBlank());
            return false;
        }
        String timestamp = null;
        String suppliedHash = null;
        for (String part : signature.split(",")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("ts=")) timestamp = trimmed.substring(3);
            else if (trimmed.startsWith("v1=")) suppliedHash = trimmed.substring(3);
        }
        if (timestamp == null || suppliedHash == null || !timestamp.matches("(?:[0-9]{10}|[0-9]{13})")
                || !suppliedHash.matches("[a-fA-F0-9]{64}")) {
            LOG.debug("Mercado Pago webhook signature rejected: malformed header");
            return false;
        }
        try {
            long signedTimestamp = Long.parseLong(timestamp);
            Instant signedAt = timestamp.length() == 10
                    ? Instant.ofEpochSecond(signedTimestamp)
                    : Instant.ofEpochMilli(signedTimestamp);
            Duration age = Duration.between(signedAt, Instant.now(clock));
            if (age.abs().compareTo(MAX_AGE) > 0) {
                LOG.debug("Mercado Pago webhook signature rejected: timestamp outside tolerance by {} seconds", age.getSeconds());
                return false;
            }
            byte[] supplied = HexFormat.of().parseHex(suppliedHash);
            boolean matches = MessageDigest.isEqual(hmac(manifest(dataId, requestId, timestamp)), supplied);
            if (!matches) {
                String lowerId = dataId.toLowerCase(Locale.ROOT);
                boolean lowerCaseMatches = !lowerId.equals(dataId)
                        && MessageDigest.isEqual(hmac(manifest(lowerId, requestId, timestamp)), supplied);
                if (lowerCaseMatches) {
                    LOG.debug("Mercado Pago webhook signature verified with lowercase order ID");
                    return true;
                }
                LOG.debug("Mercado Pago webhook signature rejected: HMAC mismatch");
            }
            return matches;
        } catch (Exception ignored) {
            LOG.debug("Mercado Pago webhook signature rejected: invalid timestamp or cryptographic input");
            return false;
        }
    }

    private String manifest(String dataId, String requestId, String timestamp) {
        return "id:" + dataId + ";request-id:" + requestId + ";ts:" + timestamp + ";";
    }

    private byte[] hmac(String manifest) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8));
    }
}
