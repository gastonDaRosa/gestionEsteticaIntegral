package com.gestionesteticaintegral.shared.validation;

import java.util.Locale;
import java.util.Set;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class NotCommonPasswordValidator implements ConstraintValidator<NotCommonPassword, String> {
    private static final Set<String> COMMON = Set.of("12345678", "123456789", "password", "contraseña", "qwerty123");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || !COMMON.contains(value.toLowerCase(Locale.ROOT));
    }


}
