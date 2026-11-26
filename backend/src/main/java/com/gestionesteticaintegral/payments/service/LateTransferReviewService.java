package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.event.BookingConfirmedEvent;
import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.payments.dto.LateTransferApproval;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/**
 * Revisión tardía de una transferencia cuya reserva venció sin que ADMIN la revisara.
 *
 * <p>Es una operación explícita y separada de la aprobación ordinaria, que sigue rechazando las retenciones
 * vencidas. Confirma la misma reserva y el mismo pago (no crea otros) solo si el comprobante sigue pendiente,
 * el turno es futuro y el horario sigue disponible según las reglas de agenda. Si no, no cambia nada y pide
 * coordinar manualmente; no hay devoluciones automáticas.
 *
 * <p>Orden de bloqueos: configuración de agenda, comprobante y reserva. La agenda va primero, como en las
 * reservas nuevas, las reprogramaciones y la continuación de pagos en línea, así que esas operaciones quedan
 * serializadas con esta. Comprobante antes que reserva, como en la aprobación y el rechazo ordinarios. El
 * vencimiento automático solo bloquea la reserva.
 */
@Service
@RequiredArgsConstructor
public class LateTransferReviewService {
    static final String CONFIRMED_STATE = "CONFIRMED:LATE_VALIDATED_TRANSFER";

    private final AgendaService agenda;
    private final PaymentProofRepository proofs;
    private final BookingRepository bookings;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final ApplicationEventPublisher events;
    private final Clock agendaClock;

    @Transactional
    public LateTransferApproval approve(UUID actorId, UUID proofId) {
        agenda.lockForPaymentProcessing();
        var proof = proofs.lockById(proofId)
                .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado"));
        var booking = bookings.lockById(proof.getPayment().getBooking().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));

        // Reintento de una revisión ya completada: misma respuesta, sin nuevos eventos ni auditorías.
        if (proof.getReviewStatus() == PaymentProofStatus.ACCEPTED && booking.getStatus() == BookingStatus.CONFIRMED)
            return LateTransferApproval.alreadyConfirmed(proof.getId(), booking.getId());
        if (proof.getReviewStatus() == PaymentProofStatus.ACCEPTED
                && booking.getStatus() == BookingStatus.CANCELLED_BY_BUSINESS
                && proof.getPayment().isRefundable()) {
            return new LateTransferApproval(proofId, booking.getId(),
                    LateTransferApproval.Outcome.REFUND_PENDING, booking.getStatus());
        }
        if (proof.getReviewStatus() != PaymentProofStatus.PENDING)
            throw new BusinessRuleException("TRANSFER_ALREADY_REVIEWED",
                    "Este comprobante ya fue revisado. Los comprobantes rechazados no se vuelven a abrir");

        var actor = users.findById(actorId).orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        var now = LocalDateTime.now(agendaClock);
        if (booking.getStatus() == BookingStatus.CANCELLED_BY_BUSINESS) {
            proof.getPayment().approve(now, null);
            proof.getPayment().markApprovedButBlocked("Transferencia acreditada para una reserva cancelada por la estética");
            proof.accept(now);
            auditLogs.save(new AuditLog(actor, "Payment:APPROVE_CANCELLED_BOOKING", proof.getPayment().getId(),
                    "PENDING_VALIDATION", "APPROVED_BUT_BLOCKED", agendaClock.instant()));
            return new LateTransferApproval(proofId, booking.getId(),
                    LateTransferApproval.Outcome.REFUND_PENDING, booking.getStatus());
        }
        if (booking.getStatus() == BookingStatus.PENDING_TRANSFER_VALIDATION) {
            if (booking.getHeldUntil() != null && now.isBefore(booking.getHeldUntil()))
                throw new BusinessRuleException("TRANSFER_NOT_EXPIRED",
                        "La transferencia sigue en plazo: aprobala desde Pendientes");
            // Plazo vencido y el proceso automático todavía no la marcó: se registra el vencimiento ahora.
            booking.expire(now);
            auditLogs.save(new AuditLog(actor, "Booking:EXPIRE", booking.getId(),
                    BookingStatus.PENDING_TRANSFER_VALIDATION.name(), BookingStatus.EXPIRED.name(), agendaClock.instant()));
        }
        if (booking.getStatus() != BookingStatus.EXPIRED)
            throw new BusinessRuleException("LATE_TRANSFER_NOT_ALLOWED",
                    "La reserva está cancelada o cerrada; esta transferencia no se puede confirmar");
        if (!booking.getStartsAt().isAfter(now))
            throw new ConflictException("LATE_TRANSFER_SLOT_PASSED",
                    "El turno ya pasó. La reserva no se confirmó: coordiná manualmente con la clienta");
        if (!agenda.availableForLatePayment(booking.getProfessionalService().getId(),
                booking.getStartsAt(), booking.getEndsAt()))
            throw new ConflictException("LATE_TRANSFER_SLOT_UNAVAILABLE",
                    "El horario ya no está disponible (está ocupado, bloqueado o el servicio o la profesional ya no "
                    + "atienden). La reserva no se confirmó: coordiná manualmente con la clienta");

        // Mismo pago y mismos importes acordados: solo cambian los estados.
        booking.confirmExpiredAfterAvailabilityCheck();
        proof.getPayment().approve(now, null);
        proof.accept(now);
        auditLogs.save(new AuditLog(actor, "Booking:CONFIRM", booking.getId(),
                BookingStatus.EXPIRED.name(), CONFIRMED_STATE, agendaClock.instant()));
        events.publishEvent(new BookingConfirmedEvent(booking.getId(), ConfirmationSource.VALIDATED_TRANSFER));
        return LateTransferApproval.confirmed(proof.getId(), booking.getId());
    }
}
