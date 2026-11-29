package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.service.BookingConfirmationService;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.payments.dto.TransferReviewPending;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/**
 * Revisión ordinaria (Pendientes) de una transferencia todavía en plazo.
 */
@Service
@RequiredArgsConstructor
public class TransferReviewService {
    static final String REJECTION_AUDIT = "Booking:REJECT_TRANSFER";

    private final PaymentProofRepository proofs;
    private final Clock agendaClock;
    private final BookingConfirmationService confirmations;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;

    @Transactional(readOnly = true)
    public List<TransferReviewPending> pending() {
        return proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING)
                .stream().map(TransferReviewPending::from).toList();
    }

    @Transactional
    public void approve(UUID userId, UUID proofId) {
        var proof = lock(proofId);
        var booking = pendingBooking(proof);

        var actor = users.findById(userId).orElse(null);
        confirmations.confirm(booking.getId(), ConfirmationSource.VALIDATED_TRANSFER, actor);

        var now = LocalDateTime.now(agendaClock);
        proof.getPayment().approve(now, null);
        proof.accept(now);
    }

    /**
     * Rechaza el comprobante, el pago y la reserva, que libera el horario. El responsable es el usuario
     * autenticado y queda en la auditoría con el motivo y los estados anteriores y nuevos.
     */
    @Transactional
    public void reject(UUID userId, UUID proofId, String reason) {
        var actor = users.findById(userId).orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        var proof = lock(proofId);
        var booking = pendingBooking(proof);
        if (reason == null || reason.isBlank() || reason.trim().length() > 500)
            throw new BusinessRuleException("REJECTION_REASON_REQUIRED", "Indicá el motivo del rechazo");

        var payment = proof.getPayment();
        var previous = booking.getStatus() + "; comprobante=" + proof.getId() + ":" + proof.getReviewStatus()
                + "; pago=" + payment.getId() + ":" + payment.getStatus();
        var now = LocalDateTime.now(agendaClock);
        payment.reject(reason);
        proof.reject(now);
        booking.cancelByBusiness(now, reason);
        auditLogs.save(new AuditLog(actor, REJECTION_AUDIT, booking.getId(), previous,
                booking.getStatus() + "; comprobante=" + proof.getReviewStatus() + "; pago=" + payment.getStatus()
                        + "; motivo=" + booking.getCancellationReason(),
                agendaClock.instant()));
    }

    private PaymentProof lock(UUID id) {
        return proofs.lockById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado"));
    }

    /** Exige que el comprobante y su reserva sigan esperando la revisión. */
    private Booking pendingBooking(PaymentProof proof) {
        var booking = proof.getPayment().getBooking();
        if (proof.getReviewStatus() != PaymentProofStatus.PENDING
                || booking.getStatus() != BookingStatus.PENDING_TRANSFER_VALIDATION)
            throw new BusinessRuleException("TRANSFER_NOT_PENDING", "La transferencia ya no está pendiente");
        return booking;
    }
}
