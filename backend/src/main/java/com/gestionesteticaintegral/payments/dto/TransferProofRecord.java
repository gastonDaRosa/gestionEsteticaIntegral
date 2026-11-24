package com.gestionesteticaintegral.payments.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;

/**
 * Fila del historial administrativo de comprobantes. El estado de revisión del comprobante y el de la
 * reserva se informan por separado: una reserva vencida puede conservar un comprobante sin revisar.
 * No incluye la ubicación del archivo.
 */
public record TransferProofRecord(UUID proofId, PaymentProofStatus reviewStatus, LocalDateTime submittedAt,
        LocalDateTime reviewedAt, BigDecimal amount, UUID bookingId, BookingStatus bookingStatus,
        String clientName, String serviceName, String professionalName, LocalDateTime startsAt,
        LocalDateTime endsAt, LocalDateTime heldUntil) {

    public static TransferProofRecord from(PaymentProof proof) {
        var payment = proof.getPayment();
        var booking = payment.getBooking();
        var client = booking.getClient();
        var offering = booking.getProfessionalService();
        return new TransferProofRecord(proof.getId(), proof.getReviewStatus(), payment.getCreatedAt(),
                proof.getReviewedAt(), payment.getAmount(), booking.getId(), booking.getStatus(),
                client.getFirstName() + (client.getLastName() == null ? "" : " " + client.getLastName()),
                offering.getTreatmentService().getName(), offering.getProfessional().getName(),
                booking.getStartsAt(), booking.getEndsAt(), booking.getHeldUntil());
    }
}
