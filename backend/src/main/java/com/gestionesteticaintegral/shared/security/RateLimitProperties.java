package com.gestionesteticaintegral.shared.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Límites de requests por IP (issue #136), configurables en {@code app.security.rate-limit}.
 * Cada grupo de endpoints tiene su propio balde: {@code capacity} requests cada {@code period}.
 */
@ConfigurationProperties("app.security.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        Limit login,
        Limit accounts,
        Limit passwordRecovery,
        Limit api) {

    public record Limit(long capacity, Duration period) {
    }

    Limit limitOf(RateLimitGroup group) {
        return switch (group) {
            case LOGIN -> login;
            case ACCOUNTS -> accounts;
            case PASSWORD_RECOVERY -> passwordRecovery;
            case API -> api;
        };
    }
}
