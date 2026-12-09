package com.gestionesteticaintegral.identity.exception;

import com.gestionesteticaintegral.shared.exception.ConflictException;

public class EmailAlreadyRegisteredException extends ConflictException {
    public EmailAlreadyRegisteredException(String message, String code) {
        super(code, message);
    }

    public static EmailAlreadyRegisteredException withGoogle() {
        return new EmailAlreadyRegisteredException(
                "Ya existe un usuario registrado con el correo electrónico y acceso mediante Google",
                "ACCOUNT_USES_GOOGLE");
    }

    public static EmailAlreadyRegisteredException withPassword() {
        return new EmailAlreadyRegisteredException(
                "Ya existe un usuario registrado con el correo electrónico y acceso mediante contraseña",
                "ACCOUNT_USES_PASSWORD");
    }

    public static EmailAlreadyRegisteredException withInvitation() {
        return new EmailAlreadyRegisteredException(
                "Ya existe un usuario registrado con el correo electrónico y acceso mediante invitación",
                "ACCOUNT_PENDING_INVITATION");
    }
}
