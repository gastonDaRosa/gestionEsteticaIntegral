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
 * Límite por IP con Tomcat real y la misma estrategia de headers que producción (native).
 * Los tests llaman desde 127.0.0.1, que Tomcat considera proxy interno: la IP del cliente
 * sale de X-Forwarded-For, como cuando la request llega por el ingress de Azure.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "app.security.rate-limit.enabled=true",
        "app.security.rate-limit.api.capacity=2",
        "app.cors.allowed-origins=http://localhost:5173" })
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class RateLimitIntegrationTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void clientIpFromTrustedProxyIsLimitedAndAnotherIpIsNot() throws Exception {
        assertThat(health("203.0.113.20").statusCode()).isEqualTo(200);
        assertThat(health("203.0.113.20").statusCode()).isEqualTo(200);

        HttpResponse<String> rejected = health("203.0.113.20");
        assertThat(rejected.statusCode()).isEqualTo(429);
        assertThat(rejected.headers().firstValue("Retry-After")).isPresent();
        // El 429 lleva CORS: el frontend puede leer el mensaje.
        assertThat(rejected.headers().firstValue("Access-Control-Allow-Origin")).contains("http://localhost:5173");

        assertThat(health("203.0.113.21").statusCode()).isEqualTo(200);
    }

    @Test
    void ipAddedByTheProxyWinsOverOneInventedByTheClient() throws Exception {
        // El cliente manda "1.1.1.x" inventado; el proxy agrega la IP real al final.
        assertThat(health("1.1.1.1, 203.0.113.30").statusCode()).isEqualTo(200);
        assertThat(health("1.1.1.2, 203.0.113.30").statusCode()).isEqualTo(200);
        assertThat(health("1.1.1.3, 203.0.113.30").statusCode()).isEqualTo(429);
    }

    private HttpResponse<String> health(String forwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/health"))
                .header("X-Forwarded-For", forwardedFor)
                .header("Origin", "http://localhost:5173")
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
