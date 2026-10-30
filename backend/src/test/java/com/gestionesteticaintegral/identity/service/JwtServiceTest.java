package com.gestionesteticaintegral.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.shared.exception.UnauthorizedException;

class JwtServiceTest {

    private static final String SECRET = "clave_de_prueba_con_al_menos_32_caracteres_ok";

    private final JwtService jwtService = new JwtService(SECRET, 60_000);

    /** El id lo genera JPA al guardar; en una prueba unitaria no hay base, así que se asigna a mano. */
    private static User savedCustomer() {
        User user = User.registerCustomer("ana@example.com", null);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    @Test
    void generatedTokenIsValidAndCarriesIdAndRole() {
        User user = savedCustomer();

        JwtService.AuthenticatedUser result = jwtService.validateToken(jwtService.generateToken(user));

        assertEquals(user.getId(), result.userId());
        assertEquals(Role.CUSTOMER, result.role());
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.generateToken(savedCustomer()) + "x";

        assertThrows(UnauthorizedException.class, () -> jwtService.validateToken(token));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtService otherService = new JwtService("otra_clave_distinta_con_mas_de_32_caracteres", 60_000);
        String token = otherService.generateToken(savedCustomer());

        assertThrows(UnauthorizedException.class, () -> jwtService.validateToken(token));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService expiredService = new JwtService(SECRET, -1_000);
        String token = expiredService.generateToken(savedCustomer());

        assertThrows(UnauthorizedException.class, () -> jwtService.validateToken(token));
    }

    @Test
    void shortSecretPreventsStartup() {
        assertThrows(IllegalStateException.class, () -> new JwtService("corta", 60_000));
    }

    @Test
    void expirationIsReportedInSeconds() {
        assertEquals(60, jwtService.getExpirationSeconds());
    }
}
