package com.gestionesteticaintegral.payments.service;

public class MercadoPagoCommunicationException extends RuntimeException {
    public MercadoPagoCommunicationException(String message) { super(message); }
    public MercadoPagoCommunicationException(String message, Throwable cause) { super(message, cause); }
}
