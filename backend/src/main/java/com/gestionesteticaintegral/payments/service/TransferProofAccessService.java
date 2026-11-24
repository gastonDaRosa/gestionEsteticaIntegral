package com.gestionesteticaintegral.payments.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.payments.dto.TransferProofFile;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/**
 * Lectura de comprobantes de transferencia según quién consulta. Solo lee: aprobar o rechazar
 * sigue siendo exclusivo de ADMIN en {@link TransferReviewService}.
 */
@Service
@RequiredArgsConstructor
public class TransferProofAccessService {
    private final PaymentProofRepository proofs;

    /**
     * Archivo de un comprobante para ADMIN (cualquiera), la clienta dueña de la reserva o el
     * colaborador asociado al profesional de la reserva. A cualquier otra persona se le responde
     * como si el comprobante no existiera, para no revelar identificadores ajenos.
     */
    @Transactional(readOnly = true)
    public TransferProofFile file(UUID userId, Role role, UUID proofId) {
        var proof = proofs.findBookingProofById(proofId)
                .filter(found -> canRead(found, userId, role))
                .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado"));
        return read(proof);
    }

    /** Archivo de cualquier comprobante, para el endpoint de revisión de ADMIN. */
    @Transactional(readOnly = true)
    public TransferProofFile file(UUID proofId) {
        return read(proofs.findBookingProofById(proofId)
                .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado")));
    }

    private static boolean canRead(PaymentProof proof, UUID userId, Role role) {
        if (role == Role.ADMIN) return true;
        var booking = proof.getPayment().getBooking();
        var client = booking.getClient().getUser();
        if (client != null && client.getId().equals(userId)) return true;
        var professional = booking.getProfessionalService().getProfessional().getUser();
        return role == Role.COLLABORATOR && professional != null && professional.getId().equals(userId);
    }

    private static TransferProofFile read(PaymentProof proof) {
        try {
            return new TransferProofFile(proof.getId(), Files.readAllBytes(Path.of(proof.getFileReference())));
        } catch (NoSuchFileException exception) {
            throw new TransferProofFileMissingException(proof.getId(), exception);
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo leer el comprobante", exception);
        }
    }
}
