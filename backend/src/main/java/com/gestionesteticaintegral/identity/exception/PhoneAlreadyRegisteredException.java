package com.gestionesteticaintegral.identity.exception;

import com.gestionesteticaintegral.shared.exception.ConflictException;

public class PhoneAlreadyRegisteredException extends ConflictException {
    public PhoneAlreadyRegisteredException() {
        super("Ya existe un usuario registrado con el número de teléfono");
    }

}
