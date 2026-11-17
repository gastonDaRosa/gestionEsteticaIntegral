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
    /** CU45 calls this only after rechecking availability under the agenda lock. */
    @Transactional
    public Booking confirmExpiredOnlinePayment(UUID bookingId) {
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
