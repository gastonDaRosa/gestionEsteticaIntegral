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
    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final PaymentProofRepository proofs;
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
            throw new BusinessRuleException("TRANSFER_HOLD_EXPIRED", "El plazo para presentar el comprobante venciÃ³");
        if (payments.existsByBookingId(bookingId))
            throw new ConflictException("TRANSFER_PROOF_EXISTS", "La reserva ya tiene un comprobante registrado");

        byte[] content;
        try {
            if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES)
                throw new BusinessRuleException("INVALID_PROOF", "ElegÃ­ un archivo PDF o imagen de hasta 10 MB");
            content = file.getBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo leer el comprobante", exception);
        }
        String extension = extension(content);
        if (extension == null)
            throw new BusinessRuleException("INVALID_PROOF", "El archivo debe ser PDF, JPG, PNG o WebP");

        var amount = booking.getAgreedDeposit().signum() > 0
                ? booking.getAgreedDeposit() : booking.getAgreedPrice();
        if (amount.signum() <= 0)
            throw new BusinessRuleException("TRANSFER_NOT_REQUIRED", "La reserva no requiere un pago");
        if (validationHoldHours <= 0)
            throw new IllegalStateException("El plazo de validaciÃ³n de transferencias no estÃ¡ configurado");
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
            var purpose = booking.getAgreedDeposit().signum() > 0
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

    private static String extension(byte[] bytes) {
        if (bytes.length >= 4 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F') return ".pdf";
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P'
                && bytes[2] == 'N' && bytes[3] == 'G') return ".png";
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) return ".jpg";
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I'
                && bytes[2] == 'F' && bytes[3] == 'F' && bytes[8] == 'W'
                && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') return ".webp";
        return null;
    }
}
