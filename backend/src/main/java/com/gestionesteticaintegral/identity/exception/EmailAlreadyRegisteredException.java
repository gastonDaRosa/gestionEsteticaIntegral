package com.gestionesteticaintegral.identity.exception;

import com.gestionesteticaintegral.shared.exception.ConflictException;

public class EmailAlreadyRegisteredException extends ConflictException {
    public EmailAlreadyRegisteredException(String message) {
        super(message);
    }

    public static EmailAlreadyRegisteredException withGoogle() {
        return new EmailAlreadyRegisteredException(
                "Ya existe un usuario registrado con el correo electrónico y acceso mediante Google");
    }

    public static EmailAlreadyRegisteredException withPassword() {
        return new EmailAlreadyRegisteredException(
                "Ya existe un usuario registrado con el correo electrónico y acceso mediante contraseña");
    }
}
