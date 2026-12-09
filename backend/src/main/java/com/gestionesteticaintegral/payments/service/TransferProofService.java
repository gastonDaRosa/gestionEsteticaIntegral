package com.gestionesteticaintegral.payments.service;

import com.gestionesteticaintegral.payments.dto.TransferProofReceipt;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentPurpose;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TransferProofService {
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final PaymentProofRepository proofs;
    private final TransferProofValidator validator;
    private final Clock agendaClock;

    @Value("${app.integrations.receipts-storage-path:./uploads/receipts}")
    private String storageDirectory;

    @Value("${app.business-rules.transfer-validation-hold-hours:24}")
    private int validationHoldHours;

    @Transactional
    public TransferProofReceipt upload(UUID userId, UUID bookingId, MultipartFile file) {
        var booking = bookings.lockOwnedById(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        if (booking.getPaymentMethod() != PaymentMethod.BANK_TRANSFER
                || booking.getStatus() != BookingStatus.PENDING_PAYMENT)
            throw new BusinessRuleException("TRANSFER_PROOF_NOT_ALLOWED",
                    "La reserva no admite un nuevo comprobante de transferencia");
        if (booking.getHeldUntil() == null || !LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil()))
            throw new BusinessRuleException("TRANSFER_HOLD_EXPIRED", "El plazo para presentar el comprobante venció");
        if (payments.existsByBookingId(bookingId))
            throw new ConflictException("TRANSFER_PROOF_EXISTS", "La reserva ya tiene un comprobante registrado");

        // Se valida antes de escribir el archivo y de crear Payment o PaymentProof: un rechazo
        // no deja rastros y la clienta puede reintentar con otro archivo.
        byte[] content = read(file);
        String extension = validator.validate(content).extension();

        var amount = booking.getRequestedPaymentAmount();
        if (amount.signum() <= 0)
            throw new BusinessRuleException("TRANSFER_NOT_REQUIRED", "La reserva no requiere un pago");
        if (validationHoldHours <= 0)
            throw new IllegalStateException("El plazo de validación de transferencias no está configurado");
        Path target = Path.of(storageDirectory).toAbsolutePath().normalize()
                .resolve(UUID.randomUUID() + extension);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        try { Files.deleteIfExists(target); }
                        catch (IOException ignored) { /* A cleanup job can remove orphan files. */ }
                    }
                }
            });
            var purpose = amount.compareTo(booking.getAgreedPrice()) < 0
                    ? PaymentPurpose.DEPOSIT : PaymentPurpose.FULL;
            var payment = Payment.forBooking(booking, purpose, amount, LocalDateTime.now(agendaClock));
            payment.awaitTransferValidation();
            payments.saveAndFlush(payment);
            var proof = proofs.saveAndFlush(new PaymentProof(payment, target.toString()));
            booking.awaitTransferValidation(LocalDateTime.now(agendaClock).plusHours(validationHoldHours));
            bookings.saveAndFlush(booking);
            return new TransferProofReceipt(proof.getId(), booking.getStatus());
        } catch (IOException | RuntimeException exception) {
            try { Files.deleteIfExists(target); } catch (IOException cleanupError) { exception.addSuppressed(cleanupError); }
            if (exception instanceof RuntimeException runtime) throw runtime;
            throw new IllegalStateException("No se pudo guardar el comprobante", exception);
        }
    }

    /** El tamaño se controla antes de leer el archivo a memoria. */
    private static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) return new byte[0];
        if (file.getSize() > TransferProofValidator.MAX_BYTES) throw TransferProofValidator.tooLarge();
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo leer el comprobante", exception);
        }
    }
}
