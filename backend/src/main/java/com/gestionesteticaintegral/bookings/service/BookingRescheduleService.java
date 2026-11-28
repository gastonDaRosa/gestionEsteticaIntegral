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
import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.notifications.service.BookingRescheduleNoticeService;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingRescheduleService {
    private final BookingRepository bookings;
    private final PaymentProofRepository proofs;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final AgendaService agenda;
    private final BookingRescheduleNoticeService notices;
    private final PlatformTransactionManager transactions;
    private final Clock agendaClock;

    @Transactional(readOnly = true)
    public BookingReschedule.Options options(UUID userId, Role role, UUID bookingId, LocalDate date) {
        var booking = bookings.findById(bookingId).orElseThrow(BookingRescheduleService::notFound);
        var now = LocalDateTime.now(agendaClock);
        requireEligible(booking, userId, role, now);
        var starts = agenda.availableStarts(booking.getProfessionalService(), date, bookingId).stream()
                .filter(start -> start.isAfter(now) && !start.equals(booking.getStartsAt())).toList();
        return new BookingReschedule.Options(StaffBookingPending.from(booking, null, proofs(bookingId)), starts);
    }

    public BookingReschedule.Result reschedule(UUID userId, Role role, UUID bookingId, BookingReschedule.Request request) {
        var updated = new TransactionTemplate(transactions).execute(status -> {
            // La agenda se bloquea antes de la reserva, como en la continuación de pagos.
            agenda.lockForPaymentProcessing();
            var booking = bookings.lockById(bookingId).orElseThrow(BookingRescheduleService::notFound);
            var now = LocalDateTime.now(agendaClock);
            requireEligible(booking, userId, role, now);
            if (!booking.getStartsAt().equals(request.expectedStartsAt())) {
                throw new ConflictException("BOOKING_CHANGED", "El horario de la reserva cambió. Revisá el turno vigente");
            }
            var start = request.startsAt();
            if (!start.isAfter(now) || start.equals(booking.getStartsAt())
                    || start.getSecond() != 0 || start.getNano() != 0) {
                throw new BusinessRuleException("INVALID_RESCHEDULE_START", "Elegí un horario futuro distinto al actual");
            }
            var treatment = booking.getProfessionalService().getTreatmentService();
            var end = start.plusMinutes(treatment.getDurationMinutes());
            agenda.requireAvailableForReschedule(booking, start, end);

            var actor = users.findById(userId).orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
            var previous = window(booking);
            booking.reschedule(start, end);
            auditLogs.save(new AuditLog(actor, "Booking:RESCHEDULE", bookingId,
                    previous, window(booking), agendaClock.instant()));
            return StaffBookingPending.from(booking, null, proofs(bookingId));
        });
        return new BookingReschedule.Result(updated, notices.enqueue(bookingId));
    }

    private List<TransferProofSummary> proofs(UUID bookingId) {
        return proofs.findBookingProofsByBookingIds(List.of(bookingId)).stream().map(TransferProofSummary::from).toList();
    }

    private static void requireEligible(Booking booking, UUID userId, Role role, LocalDateTime now) {
        var offering = booking.getProfessionalService();
        if (role != Role.ADMIN && (role != Role.COLLABORATOR
                || !offering.getProfessional().getUser().getId().equals(userId))) {
            throw notFound();
        }
        if (isEligible(booking, now)) return;
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ConflictException("BOOKING_NOT_RESCHEDULABLE",
                    "Solo se pueden reprogramar reservas confirmadas. Estado actual: " + booking.getStatus());
        }
        if (!booking.getStartsAt().isAfter(now)) {
            throw new ConflictException("BOOKING_ALREADY_STARTED", "El turno ya empezó y no se puede reprogramar");
        }
        throw new BusinessRuleException("INACTIVE_SERVICE", "El servicio de la reserva ya no está activo");
    }

    static boolean isEligible(Booking booking, LocalDateTime now) {
        return booking.getStatus() == BookingStatus.CONFIRMED
                && booking.getStartsAt().isAfter(now)
                && booking.getProfessionalService().getTreatmentService().isPublished();
    }

    private static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("Reserva no encontrada");
    }

    private static String window(Booking booking) {
        return booking.getStartsAt() + "/" + booking.getEndsAt();
    }
}
