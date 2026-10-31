package com.gestionesteticaintegral.shared.exception;

public class ConflictException extends RuntimeException {
    private final String code;

    // public ConflictException(String message) {
    // super(message);
    // }

    // public ConflictException(String message, Throwable cause) {
    // super(message, cause);
    // }

    public ConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
