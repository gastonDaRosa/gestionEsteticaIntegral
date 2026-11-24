package com.gestionesteticaintegral.payments.service;

import java.util.UUID;

/** El comprobante está registrado, pero su archivo no está en el almacenamiento. */
public class TransferProofFileMissingException extends RuntimeException {
    private final UUID proofId;

    public TransferProofFileMissingException(UUID proofId, Throwable cause) {
        super("El archivo del comprobante no está disponible", cause);
        this.proofId = proofId;
    }

    public UUID getProofId() {
        return proofId;
    }
}
