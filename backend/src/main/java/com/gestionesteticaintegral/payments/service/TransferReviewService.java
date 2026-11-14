package com.gestionesteticaintegral.payments.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.service.BookingConfirmationService;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.payments.dto.TransferReviewPending;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TransferReviewService {
    private final PaymentProofRepository proofs;
    private final Clock agendaClock;
    private final BookingConfirmationService confirmations;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public List<TransferReviewPending> pending() {
        return proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING)
                .stream().map(TransferReviewPending::from).toList();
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
    public void approve(UUID userId, UUID proofId) {
        var proof = lock(proofId);
        var booking = proof.getPayment().getBooking();
        if (proof.getReviewStatus() != PaymentProofStatus.PENDING
                || booking.getStatus() != BookingStatus.PENDING_TRANSFER_VALIDATION)
            throw new BusinessRuleException("TRANSFER_NOT_PENDING", "La transferencia ya no está pendiente");

        var actor = users.findById(userId).orElse(null);
        confirmations.confirm(booking.getId(), ConfirmationSource.VALIDATED_TRANSFER, actor);

        var now = LocalDateTime.now(agendaClock);
        proof.getPayment().approve(now, null);
        proof.accept(now);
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
