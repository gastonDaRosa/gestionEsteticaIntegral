package com.gestionesteticaintegral.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gestionesteticaintegral.shared.security.RateLimitProperties;
import com.gestionesteticaintegral.shared.security.RateLimiter;

import io.github.bucket4j.TimeMeter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Crea el {@link RateLimiter} cuando {@code app.security.rate-limit.enabled} es true.
 * SecurityConfig agrega el filtro solo si este bean existe.
 */
@Configuration
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitConfiguration {

    @Bean
    @ConditionalOnBooleanProperty("app.security.rate-limit.enabled")
    RateLimiter rateLimiter(RateLimitProperties properties, MeterRegistry meterRegistry) {
        return new RateLimiter(properties, TimeMeter.SYSTEM_NANOTIME, meterRegistry);
    }
}
