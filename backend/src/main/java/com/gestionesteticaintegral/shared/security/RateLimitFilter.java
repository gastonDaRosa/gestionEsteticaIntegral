package com.gestionesteticaintegral.shared.security;

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * Corta con 429 las requests que superan el límite de su IP (issue #136), antes de la
 * autenticación: no llegan a BCrypt, al token ni a la base.
 *
 * <p>La IP es {@code request.getRemoteAddr()}. Detrás del ingress de Azure, Tomcat la toma de
 * {@code X-Forwarded-For} solo si la conexión viene de un proxy interno
 * ({@code server.forward-headers-strategy: native}); un header inventado por el cliente no cuenta.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final RateLimiter rateLimiter;
    private final ObjectMapper mapper;

    public RateLimitFilter(RateLimiter rateLimiter, ObjectMapper mapper) {
        this.rateLimiter = rateLimiter;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        Optional<RateLimitGroup> group = RateLimitGroup.of(request.getMethod(), path);
        if (group.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        String clientIp = request.getRemoteAddr();
        Optional<Duration> retryAfter = rateLimiter.tryConsume(group.get(), clientIp);
        if (retryAfter.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        long seconds = Math.max(1, (retryAfter.get().toMillis() + 999) / 1000);
        log.warn("Límite de requests superado: grupo={} ip={} {} {}", group.get(), clientIp,
                request.getMethod(), path);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                "Hiciste demasiadas solicitudes. Esperá un momento y volvé a probar.");
        problem.setProperty("code", "TOO_MANY_REQUESTS");
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        response.setContentType("application/problem+json");
        mapper.writeValue(response.getOutputStream(), problem);
    }
}
