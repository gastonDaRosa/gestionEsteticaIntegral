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
 * No incluye la ubicación del archivo. rejectedBy y rejectionReason solo se informan para comprobantes
 * rechazados y quedan vacíos si el registro histórico no los tiene.
 */
public record TransferProofRecord(UUID proofId, PaymentProofStatus reviewStatus, LocalDateTime submittedAt,
        LocalDateTime reviewedAt, BigDecimal amount, UUID bookingId, BookingStatus bookingStatus,
        String clientName, String serviceName, String professionalName, LocalDateTime startsAt,
        LocalDateTime endsAt, LocalDateTime heldUntil, boolean lateReviewAvailable, String rejectedBy,
        String rejectionReason) {

    /**
     * @param now hora de la agenda. lateReviewAvailable indica que ADMIN puede intentar la revisión tardía:
     *            comprobante sin revisar y reserva vencida (persistida o con el plazo ya cumplido). La
     *            disponibilidad del horario se comprueba recién al confirmarla.
     */
    public static TransferProofRecord from(PaymentProof proof, LocalDateTime now, String rejectedBy,
            String rejectionReason) {
        var payment = proof.getPayment();
        var booking = payment.getBooking();
        var client = booking.getClient();
        var offering = booking.getProfessionalService();
        boolean rejected = proof.getReviewStatus() == PaymentProofStatus.REJECTED;
        return new TransferProofRecord(proof.getId(), proof.getReviewStatus(), payment.getCreatedAt(),
                proof.getReviewedAt(), payment.getAmount(), booking.getId(), booking.getStatus(),
                client.getFirstName() + (client.getLastName() == null ? "" : " " + client.getLastName()),
                offering.getTreatmentService().getName(), offering.getProfessional().getName(),
                booking.getStartsAt(), booking.getEndsAt(), booking.getHeldUntil(),
                proof.getReviewStatus() == PaymentProofStatus.PENDING
                        && (booking.getStatus() == BookingStatus.EXPIRED
                        || booking.getStatus() == BookingStatus.CANCELLED_BY_BUSINESS
                        || booking.getStatus() == BookingStatus.PENDING_TRANSFER_VALIDATION
                        && booking.getHeldUntil() != null && !now.isBefore(booking.getHeldUntil())),
                rejected ? rejectedBy : null, rejected ? rejectionReason : null);
    }
}
