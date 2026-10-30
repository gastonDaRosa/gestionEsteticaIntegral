package com.gestionesteticaintegral.identity.exception;

import com.gestionesteticaintegral.shared.exception.ConflictException;

public class PhoneAlreadyRegisteredException extends ConflictException {

    public PhoneAlreadyRegisteredException() {
        super("PHONE_ALREADY_REGISTERED", "Ya existe un usuario registrado con el número de teléfono");
    }

}
