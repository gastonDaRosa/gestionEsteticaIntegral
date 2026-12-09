package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.payments.dto.TransferProofPage;
import com.gestionesteticaintegral.payments.dto.TransferProofRecord;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;

import lombok.RequiredArgsConstructor;

/**
 * Historial administrativo de comprobantes (solo ADMIN, lo restringe el controlador). Tiene su propia
 * consulta paginada: no reemplaza la búsqueda de comprobantes del historial de Agenda.
 *
 * <p>Para cada comprobante rechazado informa quién lo rechazó y el motivo. El responsable sale de la
 * auditoría del rechazo de ese comprobante (la reserva puede tener varios). El motivo sale de su propio
 * pago, no de la cancelación de la reserva. Si falta un dato en registros históricos, queda vacío. Se
 * resuelve con una consulta de auditorías y otra de fichas de clienta por página, no por tarjeta.
 */
@Service
@RequiredArgsConstructor
public class TransferProofHistoryService {
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    private final PaymentProofRepository proofs;
    private final AuditLogRepository auditLogs;
    private final ClientRepository clients;
    private final Clock agendaClock;

    @Transactional(readOnly = true)
    public TransferProofPage list(PaymentProofStatus reviewStatus, BookingStatus bookingStatus, int page, int size) {
        var now = LocalDateTime.now(agendaClock);
        var request = PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_SIZE));
        var result = proofs.findForAdministration(reviewStatus, bookingStatus, request);
        var rejectedBy = rejectors(result.getContent());
        return TransferProofPage.from(result.map(proof -> TransferProofRecord.from(proof, now,
                rejectedBy.get(proof.getId()), rejectionReason(proof))));
    }

    /** Una sola consulta por página: auditorías de rechazo de las reservas con comprobantes rechazados. */
    private Map<UUID, String> rejectors(java.util.List<PaymentProof> page) {
        var rejected = page.stream().filter(proof -> proof.getReviewStatus() == PaymentProofStatus.REJECTED).toList();
        var names = new HashMap<UUID, String>();
        if (rejected.isEmpty()) return names;
        var bookingIds = rejected.stream().map(proof -> proof.getPayment().getBooking().getId()).distinct().toList();
        var audits = auditLogs.findByEntityAndEntityIdInOrderByOccurredAtDescIdDesc(
                TransferReviewService.REJECTION_AUDIT, bookingIds);
        var actors = new HashMap<UUID, User>();
        for (var proof : rejected) {
            audits.stream().filter(audit -> recordsRejectionOf(audit, proof)).findFirst()
                    .map(AuditLog::getActorUser).ifPresent(actor -> actors.put(proof.getId(), actor));
        }
        if (actors.isEmpty()) return names;
        var clientNames = new HashMap<UUID, String>();
        for (var client : clients.findByUserIdIn(actors.values().stream().map(User::getId).distinct().toList())) {
            clientNames.put(client.getUser().getId(),
                    (client.getFirstName() + " " + Objects.toString(client.getLastName(), "")).trim());
        }
        actors.forEach((proofId, actor) -> {
            var name = nameOf(actor, clientNames.get(actor.getId()));
            if (name != null) names.put(proofId, name);
        });
        return names;
    }

    /** La auditoría del rechazo identifica el comprobante en su estado anterior: "comprobante=<id>:PENDING". */
    private static boolean recordsRejectionOf(AuditLog audit, PaymentProof proof) {
        return audit.getEntityId().equals(proof.getPayment().getBooking().getId())
                && audit.getPreviousState() != null
                && audit.getPreviousState().contains("comprobante=" + proof.getId() + ":");
    }

    /**
     * Mismo criterio que la pantalla de Usuarios: nombre visible o, si no tiene, el nombre de su ficha de
     * clienta. Nunca el correo; sin ninguno de los dos queda vacío.
     */
    private static String nameOf(User user, String clientName) {
        var name = user.getDisplayName();
        if (name != null && !name.isBlank()) return name.trim();
        return clientName == null || clientName.isBlank() ? null : clientName;
    }

    private static String rejectionReason(PaymentProof proof) {
        var payment = proof.getPayment();
        return proof.getReviewStatus() == PaymentProofStatus.REJECTED && payment.getStatus() == PaymentStatus.REJECTED
                ? payment.getStatusReason() : null;
    }
}
