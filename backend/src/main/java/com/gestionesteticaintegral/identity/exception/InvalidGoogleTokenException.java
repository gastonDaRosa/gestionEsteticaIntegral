package com.gestionesteticaintegral.identity.exception;

import com.gestionesteticaintegral.shared.exception.UnauthorizedException;

public class InvalidGoogleTokenException extends UnauthorizedException {
    public InvalidGoogleTokenException(String message) {
        super(message);
    }

    public InvalidGoogleTokenException(String message, Throwable cause) {
        super(message, cause);
    }

}
