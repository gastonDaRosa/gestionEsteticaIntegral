package com.gestionesteticaintegral.catalog.validation;

import com.gestionesteticaintegral.catalog.dto.ServiceRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ServiceAmountsValidator implements ConstraintValidator<ValidServiceAmounts, ServiceRequest> {
    @Override
    public boolean isValid(ServiceRequest request, ConstraintValidatorContext context) {
        // Los campos obligatorios se validan por separado con @NotNull.
        if (request == null || request.currentPrice() == null || request.currentDeposit() == null
                || request.currentDeposit().compareTo(request.currentPrice()) <= 0) {
            return true;
        }
        // Asocia el error con la seña para mostrarlo junto al campo del formulario.
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("currentDeposit").addConstraintViolation();
        return false;
    }
}
