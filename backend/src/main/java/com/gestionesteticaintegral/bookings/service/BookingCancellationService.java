package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.bookings.dto.BookingCancellationResult;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.notifications.service.BookingCancellationNoticeService;
import com.gestionesteticaintegral.payments.service.MercadoPagoCancellationRequests;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/** CU14: la clienta cancela una reserva propia desde la web. */
@Service
@RequiredArgsConstructor
public class BookingCancellationService {
    private final BookingRepository bookings;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final AgendaService agenda;
    private final BookingCancellationNoticeService notices;
    private final PlatformTransactionManager transactions;
    private final BookingQueryService queries;
    private final Clock agendaClock;
    private final MercadoPagoCancellationRequests mercadoPagoCancellations;

    /** Resultado interno de la transacción: la reserva y si esta llamada fue la que la canceló. */
    private record Outcome(Booking booking, boolean cancelledNow) { }

    public BookingCancellationResult cancelOwn(UUID userId, UUID bookingId) {
        var outcome = new TransactionTemplate(transactions).execute(status -> {
            // Se bloquea la agenda antes que la reserva, igual que el webhook de Mercado Pago,
            // para que una acreditación concurrente no choque con la cancelación.
            agenda.lockForPaymentProcessing();
            var booking = bookings.lockOwnedById(bookingId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));

            // Doble envío: devuelve el mismo resultado sin error y sin auditar de nuevo.
            if (booking.getStatus() == BookingStatus.CANCELLED_BY_CLIENT) {
                return new Outcome(booking, false);
            }
            if (!CancellationPolicy.isCancellableByClient(booking.getStatus())) {
                throw new ConflictException("BOOKING_NOT_CANCELLABLE", "Esta reserva ya no se puede cancelar.");
            }
            var now = LocalDateTime.now(agendaClock);
            if (!CancellationPolicy.allowsSelfService(booking.getStartsAt(), now)) {
                throw new BusinessRuleException("CANCELLATION_TOO_LATE",
                        "Faltan menos de 24 horas para tu turno. Para cancelarlo, comunicate con la estética.");
            }

            var previous = booking.getStatus().name();
            booking.cancelByClient(now, "Cancelada por la clienta desde la web");
            mercadoPagoCancellations.requestFor(bookingId, now);
            var actor = users.findById(userId)
                    .orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
            auditLogs.save(new AuditLog(actor, "Booking:CANCEL", bookingId,
                    previous, "CANCELLED_BY_CLIENT:WEB", agendaClock.instant()));
            return new Outcome(booking, true);
        });

        // Fuera de la transacción: si el aviso falla, la cancelación ya quedó confirmada (ER3, RNF4).
        var noticeQueued = outcome.cancelledNow() && notices.enqueue(bookingId);
        return new BookingCancellationResult(queries.mineById(userId, bookingId), noticeQueued);
    }
}
