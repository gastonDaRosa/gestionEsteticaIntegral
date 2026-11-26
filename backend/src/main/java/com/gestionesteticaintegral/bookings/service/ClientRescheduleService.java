package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.bookings.dto.BookingReschedule;
import com.gestionesteticaintegral.bookings.dto.ClientRescheduleResult;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.notifications.service.BookingRescheduleNoticeService;
import com.gestionesteticaintegral.notifications.service.ClientRescheduleAdminNoticeService;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ClientRescheduleService {
    private final BookingRepository bookings;
    private final AgendaService agenda;
    private final Clock agendaClock;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final BookingQueryService queries;
    private final BookingRescheduleNoticeService notices;
    private final PlatformTransactionManager transactions;
    private final ClientRescheduleAdminNoticeService adminNotices;

    @Transactional(readOnly = true)
    public List<LocalDateTime> options(UUID userId, UUID bookingId, LocalDate date) {
        var booking = bookings.findOwnedById(bookingId, userId).orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        var now = LocalDateTime.now(agendaClock);
        requireEligible(booking, now);
        return agenda.availableStartsForClient(booking.getProfessionalService(), date, bookingId).stream()
            .filter(start -> !start.equals(booking.getStartsAt())).toList();
    }

    private void requireEligible(Booking booking, LocalDateTime now) {
        if (!ReschedulePolicy.isReschedulableByClient(booking.getStatus())) {
            throw new ConflictException("BOOKING_NOT_RESCHEDULABLE", "Esta reserva ya no se puede reprogramar.");
        }
        if (!ReschedulePolicy.hasRescheduleLeft(booking.getClientRescheduleCount())) {
            throw new ConflictException("RESCHEDULE_LIMIT_REACHED", "Este turno ya fue reprogramado una vez. Para otro cambio, comunicate con la estética.");
        }
        if (!ReschedulePolicy.allowsSelfService(booking.getStartsAt(), now)) {
            throw new BusinessRuleException("RESCHEDULE_TOO_LATE", "Faltan menos de 24 horas para tu turno. Para cambiarlo, comunicate con la estética.");
        }
    }

    public ClientRescheduleResult rescheduleOwn(UUID userId, UUID bookingId, BookingReschedule.Request request) {
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            agenda.lockForPaymentProcessing();
            var booking = bookings.lockOwnedById(bookingId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
            var now = LocalDateTime.now(agendaClock);
            requireEligible(booking, now);
            if (!request.expectedStartsAt().equals(booking.getStartsAt())) {
                throw new ConflictException("BOOKING_CHANGED", "Tu turno cambió mientras lo reprogramabas. Actualizá la página e intentá de nuevo.");
            }
            var start = request.startsAt();
            if (start.equals(booking.getStartsAt())) {
                throw new BusinessRuleException("INVALID_RESCHEDULE_START", "Elegí un horario distinto al actual");
            }
            var treatment = booking.getProfessionalService().getTreatmentService();
            var end = start.plusMinutes(treatment.getDurationMinutes());
            agenda.requireAvailableForReschedule(booking, start, end);
            if (!agenda.availableStartsForClient(booking.getProfessionalService(), start.toLocalDate(), bookingId).contains(start)) {
                throw new BusinessRuleException("INVALID_RESCHEDULE_START", "Elegí un horario disponible de la lista");
            }
            var previous = window(booking);
            booking.rescheduleByClient(start, end);
            var actor = users.findById(userId).orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
            auditLogs.save(new AuditLog(actor, "Booking:RESCHEDULE", bookingId,
                    previous, window(booking) + ":CLIENT_WEB", agendaClock.instant()));
        });
        var noticeQueued = notices.enqueue(bookingId);
        adminNotices.enqueue(bookingId);
        return new ClientRescheduleResult(queries.mineById(userId, bookingId), noticeQueued);
    }

    private static String window(Booking booking) {
        return booking.getStartsAt() + "/" + booking.getEndsAt();
    }
}
