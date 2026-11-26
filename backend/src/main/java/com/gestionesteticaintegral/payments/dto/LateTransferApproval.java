package com.gestionesteticaintegral.payments.dto;

import java.util.UUID;

import com.gestionesteticaintegral.domain.BookingStatus;

/**
 * Resultado de la revisión tardía. ALREADY_CONFIRMED responde a un reintento de una revisión ya
 * completada, sin repetir cambios.
 */
public record LateTransferApproval(UUID proofId, UUID bookingId, Outcome outcome, BookingStatus bookingStatus) {
    public enum Outcome { CONFIRMED, ALREADY_CONFIRMED, REFUND_PENDING }

    public static LateTransferApproval confirmed(UUID proofId, UUID bookingId) {
        return new LateTransferApproval(proofId, bookingId, Outcome.CONFIRMED, BookingStatus.CONFIRMED);
    }

    public static LateTransferApproval alreadyConfirmed(UUID proofId, UUID bookingId) {
        return new LateTransferApproval(proofId, bookingId, Outcome.ALREADY_CONFIRMED, BookingStatus.CONFIRMED);
    }
}
