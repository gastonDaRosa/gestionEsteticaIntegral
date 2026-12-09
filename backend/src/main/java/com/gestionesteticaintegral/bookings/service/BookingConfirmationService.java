package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.event.BookingConfirmedEvent;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingConfirmationService {

    private final BookingRepository bookings;
    private final Clock agendaClock;
    private final AuditLogRepository auditLogs;
    private final ApplicationEventPublisher events;
    private final AgendaService agenda;

    @Transactional
    public Booking confirm(UUID bookingId, ConfirmationSource source, User actor) {
        Booking booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada."));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            return booking;
        }

        if (booking.getStatus() != source.getRequiredStatus()) {
            throw new BusinessRuleException("BOOKING_NOT_CONFIRMABLE", "La reserva no está pendiente de esta confirmación");
        }

        if (booking.getHeldUntil() == null || !LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil())) {
            throw new BusinessRuleException("BOOKING_HOLD_EXPIRED", "El plazo del turno venció. Revisá la disponibilidad antes de resolverlo");
        }

        var previousStatus = booking.getStatus().name();

        booking.confirm();

        auditLogs.save(new AuditLog(actor, "Booking:CONFIRM", booking.getId(),
                previousStatus, "CONFIRMED:" + source.name(), agendaClock.instant()));

        events.publishEvent(new BookingConfirmedEvent(booking.getId(), source));

        return booking;
    }
    /** CU45 llama a este método solo después del commit que conserva la aprobación del pago. */
    @Transactional
    public boolean continueApprovedOnlinePayment(UUID bookingId) {
        agenda.lockForPaymentProcessing();
        var booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        if (booking.getStatus() == BookingStatus.CONFIRMED) return true;
        var now = LocalDateTime.now(agendaClock);
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT && booking.getHeldUntil() != null) {
            if (now.isBefore(booking.getHeldUntil())) {
                confirm(bookingId, ConfirmationSource.APPROVED_ONLINE_PAYMENT, null); return true;
            }
            booking.expire(now);
        }
        if (booking.getStatus() != BookingStatus.EXPIRED) return false;
        if (!agenda.availableForLatePayment(booking.getProfessionalService().getId(),
                booking.getStartsAt(), booking.getEndsAt())) return false;
        confirmExpiredOnlinePayment(bookingId); return true;
    }

    /** Solo se llama dentro de la transacción de continuación, con el bloqueo adquirido y la disponibilidad revalidada. */
    private Booking confirmExpiredOnlinePayment(UUID bookingId) {
        var booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        if (booking.getStatus() == BookingStatus.CONFIRMED) return booking;
        booking.confirmExpiredAfterAvailabilityCheck();
        auditLogs.save(new AuditLog(null, "Booking:CONFIRM", booking.getId(),
                "EXPIRED", "CONFIRMED:" + ConfirmationSource.APPROVED_ONLINE_PAYMENT.name(), agendaClock.instant()));
        events.publishEvent(new BookingConfirmedEvent(booking.getId(), ConfirmationSource.APPROVED_ONLINE_PAYMENT));
        return booking;
    }
}
