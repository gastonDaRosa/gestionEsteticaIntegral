package com.gestionesteticaintegral.identity.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** Valida las anotaciones de RegisterRequest sin levantar Spring. */
class RegisterRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private static RegisterRequest request(String email, String phone, String password, Boolean consent) {
        return new RegisterRequest("Ana", "Pérez", email, phone, password, consent, "1.0");
    }

    private static Set<String> invalidFields(RegisterRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }

    @Test
    void validRequestHasNoErrors() {
        assertTrue(invalidFields(request("ana.perez@example.com", "+59899123456", "tulipan-rojo-2026", true))
                .isEmpty());
    }

    @Test
    void phoneIsRequiredAndMustBeNumeric() {
        assertEquals(Set.of("phone"), invalidFields(request("ana.perez@example.com", null, "tulipan-rojo-2026", true)));
        assertEquals(Set.of("phone"), invalidFields(request("ana.perez@example.com", "099 123 456", "tulipan-rojo-2026", true)));
    }

    @Test
    void emailMustBeValid() {
        assertEquals(Set.of("email"), invalidFields(request("no-es-un-email", "+59899123456", "tulipan-rojo-2026", true)));
    }

    @Test
    void passwordMustHaveAtLeastEightCharacters() {
        assertEquals(Set.of("password"), invalidFields(request("ana.perez@example.com", "+59899123456", "corta1", true)));
    }

    @Test
    void passwordCannotBeCommon() {
        assertEquals(Set.of("password"), invalidFields(request("ana.perez@example.com", "+59899123456", "12345678", true)));
    }

    @Test
    void passwordCannotContainTheEmailUser() {
        assertEquals(Set.of("passwordUnrelatedToEmail"),
                invalidFields(request("ana.perez@example.com", "+59899123456", "ANA.PEREZ2026", true)));
    }

    @Test
    void shortEmailUserIsNotCheckedInsidePassword() {
        // "ana" tiene menos de 4 caracteres: si se revisara, rechazaría cualquier contraseña con "ana"
        assertTrue(invalidFields(request("ana@example.com", "+59899123456", "banana-split-2026", true)).isEmpty());
    }

    @Test
    void consentMustBeAccepted() {
        assertEquals(Set.of("consentAccepted"),
                invalidFields(request("ana.perez@example.com", "+59899123456", "tulipan-rojo-2026", false)));
    }
}
