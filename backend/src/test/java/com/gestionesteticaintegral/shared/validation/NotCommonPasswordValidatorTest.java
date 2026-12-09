package com.gestionesteticaintegral.shared.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NotCommonPasswordValidatorTest {

    private final NotCommonPasswordValidator validator = new NotCommonPasswordValidator();

    @Test
    void rejectsCommonPasswordsIgnoringCase() {
        assertFalse(validator.isValid("12345678", null));
        assertFalse(validator.isValid("PassWord", null));
    }

    @Test
    void acceptsUncommonPassword() {
        assertTrue(validator.isValid("tulipan-rojo-2026", null));
    }

    @Test
    void leavesNullToNotBlank() {
        assertTrue(validator.isValid(null, null));
    }
}
