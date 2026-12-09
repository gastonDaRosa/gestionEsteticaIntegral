package com.gestionesteticaintegral.payments.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;

/**
 * Datos de un comprobante de transferencia que se pueden mostrar junto a su reserva.
 * No incluye la ubicación del archivo: se descarga con su identificador.
 */
public record TransferProofSummary(UUID proofId, PaymentProofStatus reviewStatus,
        LocalDateTime submittedAt, LocalDateTime reviewedAt) {
    public static TransferProofSummary from(PaymentProof proof) {
        return new TransferProofSummary(proof.getId(), proof.getReviewStatus(),
                proof.getPayment().getCreatedAt(), proof.getReviewedAt());
    }
}
