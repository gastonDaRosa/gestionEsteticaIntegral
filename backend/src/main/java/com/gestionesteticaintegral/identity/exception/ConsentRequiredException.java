package com.gestionesteticaintegral.identity.exception;

import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

public class ConsentRequiredException extends BusinessRuleException {

    public ConsentRequiredException() {
        super("CONSENT_REQUIRED",
                "Debe aceptar la política de privacidad para crear la cuenta");
    }

}
