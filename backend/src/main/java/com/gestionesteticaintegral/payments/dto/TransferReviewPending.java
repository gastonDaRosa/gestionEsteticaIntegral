package com.gestionesteticaintegral.payments.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.gestionesteticaintegral.domain.PaymentProof;

public record TransferReviewPending(UUID proofId, UUID bookingId, String clientName,
        LocalDateTime startsAt, LocalDateTime heldUntil, String serviceName) {
    public static TransferReviewPending from(PaymentProof proof) {
        var booking = proof.getPayment().getBooking();
        var client = booking.getClient();
        return new TransferReviewPending(proof.getId(), booking.getId(),
                client.getFirstName() + " " + (client.getLastName() == null ? "" : client.getLastName()),
                booking.getStartsAt(), booking.getHeldUntil(),
                booking.getProfessionalService().getTreatmentService().getName());
    }
}
