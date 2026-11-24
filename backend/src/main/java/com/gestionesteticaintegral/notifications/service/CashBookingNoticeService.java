package com.gestionesteticaintegral.notifications.service;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.bookings.event.CashBookingDecidedEvent;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Notification;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class CashBookingNoticeService {
    private final BookingRepository bookings;
    private final NotificationRepository notifications;
    private final AuditLogRepository auditLogs;
    private final PlatformTransactionManager transactions;
    private final Clock agendaClock;

    @TransactionalEventListener
    public void queueNotice(CashBookingDecidedEvent event) {
        var transaction = new TransactionTemplate(transactions);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        var eventType = event.approved() ? "CASH_BOOKING_APPROVED" : "CASH_BOOKING_REJECTED";
        try {
            transaction.executeWithoutResult(status -> {
                var booking = bookings.findById(event.bookingId()).orElseThrow();
                var client = booking.getClient();
                var user = client.getUser();
                var phone = user == null ? null : user.getPhone();
                if (phone == null || phone.isBlank()) {
                    log.warn("Aviso CU24 {} sin teléfono para la reserva {}", eventType, event.bookingId());
                    return;
                }
                notifications.save(Notification.forClient(client, eventType, phone, booking, agendaClock.instant()));
            });
        } catch (RuntimeException failure) {
            log.warn("No se pudo registrar el aviso CU24 de la reserva {}", event.bookingId(), failure);
            try {
                transaction.executeWithoutResult(status -> auditLogs.save(new AuditLog(null,
                        "Booking:CASH_NOTICE_FAILED", event.bookingId(), eventType, "QUEUE_FAILED", agendaClock.instant())));
            } catch (RuntimeException auditFailure) {
                log.warn("No se pudo guardar el fallo de aviso CU24 de la reserva {}", event.bookingId(), auditFailure);
            }
        }
    }
}
