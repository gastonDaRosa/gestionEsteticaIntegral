package com.gestionesteticaintegral.catalog.validation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.annotation.ElementType;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ServiceAmountsValidator.class)
public @interface ValidServiceAmounts {
    String message() default "La seña no puede superar el precio";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
