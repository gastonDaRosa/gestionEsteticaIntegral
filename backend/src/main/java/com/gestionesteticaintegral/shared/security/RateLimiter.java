package com.gestionesteticaintegral.shared.security;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Un balde de fichas por grupo de endpoints e IP (Bucket4j). Los baldes viven en memoria
 * (Caffeine) y se descartan cuando la IP deja de usarse: pasado el período más largo,
 * un balde sin uso ya estaría lleno, así que olvidarlo no cambia nada.
 *
 * <p>En memoria alcanza mientras el backend corre en una sola instancia (main.bicep fija
 * maxReplicas: 1). Con varias, cada una contaría por separado y habría que pasar a
 * Bucket4j con Redis o Postgres.
 */
public class RateLimiter {

    private static final long MAX_TRACKED_KEYS = 100_000;

    private final RateLimitProperties properties;
    private final TimeMeter timeMeter;
    private final MeterRegistry meterRegistry;
    private final Cache<String, Bucket> buckets;

    public RateLimiter(RateLimitProperties properties, TimeMeter timeMeter, MeterRegistry meterRegistry) {
        this.properties = properties;
        this.timeMeter = timeMeter;
        this.meterRegistry = meterRegistry;
        Duration longestPeriod = Arrays.stream(RateLimitGroup.values())
                .map(group -> properties.limitOf(group).period())
                .max(Duration::compareTo)
                .orElseThrow();
        this.buckets = Caffeine.newBuilder()
                .expireAfterAccess(longestPeriod)
                .maximumSize(MAX_TRACKED_KEYS)
                .build();
    }

    /**
     * Consume una ficha del balde de esa IP para ese grupo.
     *
     * @return vacío si la request puede seguir; si no, cuánto falta para la próxima ficha
     */
    public Optional<Duration> tryConsume(RateLimitGroup group, String clientIp) {
        Bucket bucket = buckets.get(group.name() + '|' + clientIp, key -> newBucket(group));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return Optional.empty();
        }
        meterRegistry.counter("security.rate_limit.rejected", "group", group.name()).increment();
        return Optional.of(Duration.ofNanos(probe.getNanosToWaitForRefill()));
    }

    private Bucket newBucket(RateLimitGroup group) {
        RateLimitProperties.Limit limit = properties.limitOf(group);
        return Bucket.builder()
                .addLimit(bandwidth -> bandwidth.capacity(limit.capacity())
                        .refillGreedy(limit.capacity(), limit.period()))
                .withCustomTimePrecision(timeMeter)
                .build();
    }
}
