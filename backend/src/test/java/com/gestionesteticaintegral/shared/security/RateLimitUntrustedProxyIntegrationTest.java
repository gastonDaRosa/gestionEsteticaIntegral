package com.gestionesteticaintegral.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.gestionesteticaintegral.TestcontainersConfiguration;

/**
 * Si la conexión no viene de un proxy de confianza, X-Forwarded-For se ignora: cambiar el
 * header no da un balde nuevo. Acá ninguna IP es proxy interno, así que 127.0.0.1 es el cliente.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.internal-proxies=192\\.0\\.2\\.250",
        "app.security.rate-limit.enabled=true",
        "app.security.rate-limit.api.capacity=2" })
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class RateLimitUntrustedProxyIntegrationTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void forwardedForFromAnUntrustedSourceIsIgnored() throws Exception {
        assertThat(health("203.0.113.40")).isEqualTo(200);
        assertThat(health("203.0.113.41")).isEqualTo(200);
        assertThat(health("203.0.113.42")).isEqualTo(429);
    }

    private int health(String forwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/health"))
                .header("X-Forwarded-For", forwardedFor)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
