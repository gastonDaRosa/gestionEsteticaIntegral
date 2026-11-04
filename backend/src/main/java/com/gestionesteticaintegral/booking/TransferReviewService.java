package com.gestionesteticaintegral.booking;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TransferReviewService {
    private final PaymentProofRepository proofs;
    private final Clock agendaClock;

    public record Pending(UUID proofId, UUID bookingId, String clientName,
            LocalDateTime startsAt, LocalDateTime heldUntil, String serviceName) {
        static Pending from(PaymentProof proof) {
            var booking = proof.getPayment().getBooking();
            var client = booking.getClient();
            return new Pending(proof.getId(), booking.getId(),
                    client.getFirstName() + " " + (client.getLastName() == null ? "" : client.getLastName()),
                    booking.getStartsAt(), booking.getHeldUntil(),
                    booking.getProfessionalService().getTreatmentService().getName());
        }
    }

    @Transactional(readOnly = true)
    public List<Pending> pending() {
        return proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING)
                .stream().map(Pending::from).toList();
    }

    @Transactional(readOnly = true)
    public byte[] content(UUID proofId) {
        var proof = find(proofId);
        try {
            return Files.readAllBytes(Path.of(proof.getFileReference()));
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo leer el comprobante", exception);
        }
    }

    @Transactional
    public void approve(UUID proofId) {
        var proof = lock(proofId);
        var booking = proof.getPayment().getBooking();
        if (proof.getReviewStatus() != PaymentProofStatus.PENDING
                || booking.getStatus() != BookingStatus.PENDING_TRANSFER_VALIDATION)
            throw new BusinessRuleException("TRANSFER_NOT_PENDING", "La transferencia ya no está pendiente");
        var now = LocalDateTime.now(agendaClock);
        if (booking.getHeldUntil() == null || !now.isBefore(booking.getHeldUntil()))
            throw new BusinessRuleException("TRANSFER_HOLD_EXPIRED",
                    "El plazo de reserva venció. Revisá manualmente la disponibilidad antes de resolver el pago");
        proof.getPayment().approve(now, null);
        proof.accept(now);
        booking.confirm();
    }

    @Transactional
    public void reject(UUID proofId, String reason) {
        var proof = lock(proofId);
        var booking = proof.getPayment().getBooking();
        if (proof.getReviewStatus() != PaymentProofStatus.PENDING
                || booking.getStatus() != BookingStatus.PENDING_TRANSFER_VALIDATION)
            throw new BusinessRuleException("TRANSFER_NOT_PENDING", "La transferencia ya no está pendiente");
        if (reason == null || reason.isBlank() || reason.trim().length() > 500)
            throw new BusinessRuleException("REJECTION_REASON_REQUIRED", "Indicá el motivo del rechazo");
        var now = LocalDateTime.now(agendaClock);
        proof.getPayment().reject(reason);
        proof.reject(now);
        booking.cancelByBusiness(now, reason);
    }

    private PaymentProof find(UUID id) {
        return proofs.findBookingProofById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado"));
    }

    private PaymentProof lock(UUID id) {
        return proofs.lockById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado"));
    }
}
