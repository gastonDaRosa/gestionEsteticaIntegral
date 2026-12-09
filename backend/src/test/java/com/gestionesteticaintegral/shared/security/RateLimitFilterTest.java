package com.gestionesteticaintegral.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.bucket4j.TimeMeter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import tools.jackson.databind.ObjectMapper;

/** Reglas del límite por IP con un reloj simulado: no hace falta esperar a que se repongan las fichas. */
class RateLimitFilterTest {

    private static final RateLimitProperties PROPERTIES = new RateLimitProperties(true,
            new RateLimitProperties.Limit(10, Duration.ofMinutes(1)),
            new RateLimitProperties.Limit(5, Duration.ofHours(1)),
            new RateLimitProperties.Limit(5, Duration.ofHours(1)),
            new RateLimitProperties.Limit(300, Duration.ofMinutes(1)));

    private final FakeTimeMeter time = new FakeTimeMeter();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RateLimitFilter(new RateLimiter(PROPERTIES, time, meters), new ObjectMapper());
    }

    @Test
    void eleventhLoginFromTheSameIpInAMinuteGets429WithRetryAfter() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(send("POST", "/api/v1/auth/login", "203.0.113.1").getStatus()).isEqualTo(200);
        }

        MockHttpServletResponse rejected = send("POST", "/api/v1/auth/login", "203.0.113.1");

        assertThat(rejected.getStatus()).isEqualTo(429);
        // 10 fichas por minuto se reponen de a una cada 6 segundos.
        assertThat(rejected.getHeader("Retry-After")).isEqualTo("6");
        assertThat(rejected.getContentType()).isEqualTo("application/problem+json");
        assertThat(rejected.getContentAsString()).contains("\"code\":\"TOO_MANY_REQUESTS\"");
        assertThat(meters.counter("security.rate_limit.rejected", "group", "LOGIN").count()).isEqualTo(1);
    }

    @Test
    void rejectedRequestDoesNotReachTheRestOfTheChain() throws Exception {
        exhaust("POST", "/api/v1/auth/login", "203.0.113.2", 10);

        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request("POST", "/api/v1/auth/login", "203.0.113.2"), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void anotherIpIsNotAffected() throws Exception {
        exhaust("POST", "/api/v1/auth/login", "203.0.113.3", 10);

        assertThat(send("POST", "/api/v1/auth/login", "203.0.113.3").getStatus()).isEqualTo(429);
        assertThat(send("POST", "/api/v1/auth/login", "198.51.100.3").getStatus()).isEqualTo(200);
    }

    @Test
    void requestsAreAllowedAgainOnceTokensAreRefilled() throws Exception {
        exhaust("POST", "/api/v1/auth/login", "203.0.113.4", 10);
        assertThat(send("POST", "/api/v1/auth/login", "203.0.113.4").getStatus()).isEqualTo(429);

        time.advance(Duration.ofSeconds(6));
        assertThat(send("POST", "/api/v1/auth/login", "203.0.113.4").getStatus()).isEqualTo(200);
        assertThat(send("POST", "/api/v1/auth/login", "203.0.113.4").getStatus()).isEqualTo(429);

        time.advance(Duration.ofMinutes(1));
        exhaust("POST", "/api/v1/auth/login", "203.0.113.4", 10);
    }

    @Test
    void eachGroupHasItsOwnBucket() throws Exception {
        exhaust("POST", "/api/v1/auth/login", "203.0.113.5", 10);
        assertThat(send("POST", "/api/v1/auth/login", "203.0.113.5").getStatus()).isEqualTo(429);

        assertThat(send("GET", "/api/v1/catalog/public/services", "203.0.113.5").getStatus()).isEqualTo(200);
        exhaust("POST", "/api/v1/auth/register", "203.0.113.5", 5);
        assertThat(send("POST", "/api/v1/auth/register", "203.0.113.5").getStatus()).isEqualTo(429);
    }

    @Test
    void webhooksAndPreflightAreNeverLimited() throws Exception {
        exhaust("POST", "/api/v1/webhooks/mercadopago", "203.0.113.6", 400);
        exhaust("OPTIONS", "/api/v1/auth/login", "203.0.113.6", 50);
    }

    private void exhaust(String method, String path, String ip, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            assertThat(send(method, path, ip).getStatus()).as("request %d", i + 1).isEqualTo(200);
        }
    }

    private MockHttpServletResponse send(String method, String path, String ip) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request(method, path, ip), response, new MockFilterChain());
        return response;
    }

    private static MockHttpServletRequest request(String method, String path, String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(ip);
        return request;
    }

    private static final class FakeTimeMeter implements TimeMeter {
        private long nanos;

        void advance(Duration duration) {
            nanos += duration.toNanos();
        }

        @Override
        public long currentTimeNanos() {
            return nanos;
        }

        @Override
        public boolean isWallClockBased() {
            return false;
        }
    }
}
