package com.gestionesteticaintegral.payments.service;

import java.time.*;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import com.gestionesteticaintegral.bookings.service.*;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service @RequiredArgsConstructor @Slf4j
public class OnlinePaymentContinuationService {
    private final OnlinePaymentContinuationRepository continuations;
    private final OnlinePaymentNoticeRepository notices;
    private final BookingRepository bookings;
    private final AgendaService agenda;
    private final MercadoPagoOrderRepository orders;
    private final LatePaymentIncidentRepository incidents;
    private final BookingConfirmationService confirmations;
    private final PlatformTransactionManager transactionManager;
    private final Clock agendaClock;
    private TransactionTemplate tx() {
        var tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW); return tx;
    }
    public void processForOrder(UUID orderId) { continuations.findIdForOrder(orderId).ifPresent(this::process); }
    public void processDue() {
        continuations.due(LocalDateTime.now(agendaClock), PageRequest.of(0, 50)).forEach(this::process);
    }
    public void process(UUID id) {
        try {
            tx().executeWithoutResult(status -> {
                var bookingId = continuations.findBookingId(id).orElse(null);
                if (bookingId == null) return;
                // Mismo orden de bloqueos que al crear una reserva: agenda, reserva, orden y tarea.
                agenda.lockForPaymentProcessing();
                var booking = bookings.lockById(bookingId).orElseThrow();
                var task = continuations.lockById(id).orElseThrow();
                if (task.getStatus() != PaymentContinuationStatus.PENDING) return;
                var order = orders.lockById(task.getOrder().getId()).orElseThrow();
                if (order.getPayment().getStatus() != PaymentStatus.APPROVED) {
                    task.complete(false); return;
                }
                boolean confirmed = confirmations.continueApprovedOnlinePayment(bookingId);
                var now = LocalDateTime.now(agendaClock);
                if (!confirmed) {
                    var reason = "Pago aprobado; el turno no puede confirmarse automaticamente y requiere coordinacion.";
                    order.getPayment().markApprovedButBlocked(reason);
                    if (!incidents.existsByPaymentId(order.getPayment().getId())) {
                        var released = booking.getCancelledAt() != null ? booking.getCancelledAt()
                                : booking.getHeldUntil() != null && !booking.getHeldUntil().isAfter(now) ? booking.getHeldUntil() : now;
                        incidents.save(new LatePaymentIncident(order.getPayment(), reason, now, released));
                    }
                }
                task.complete(confirmed);
                String event = confirmed ? "ONLINE_PAYMENT_CONFIRMED" : "ONLINE_PAYMENT_REVIEW";
                if (!notices.existsByOrderIdAndEventType(order.getId(), event))
                    notices.save(new OnlinePaymentNotice(order, event, now));
            });
        } catch (RuntimeException exception) {
            log.warn("No se pudo continuar la reserva del pago CU45 {}. La aprobacion sigue registrada.", id, exception);
            try { tx().executeWithoutResult(status -> continuations.lockById(id)
                    .ifPresent(task -> task.failed(LocalDateTime.now(agendaClock)))); }
            catch (RuntimeException unavailable) { log.warn("No se pudo registrar el reintento CU45 {}", id, unavailable); }
        }
    }
}
