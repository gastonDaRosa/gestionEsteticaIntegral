package com.gestionesteticaintegral.notifications.service;

import java.time.*;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Entrega persistente a CU49: preparar un aviso no puede revertir un pago aprobado. */
@Service @RequiredArgsConstructor @Slf4j
public class OnlinePaymentNotificationService {
    private final OnlinePaymentNoticeRepository notices;
    private final NotificationRepository notifications;
    private final BookingRepository bookings;
    private final UserRepository users;
    private final PlatformTransactionManager transactionManager;
    private final Clock agendaClock;
    private TransactionTemplate tx() {
        var tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW); return tx;
    }
    public void processForOrder(UUID orderId) { notices.pendingForOrder(orderId).forEach(this::process); }
    public void processDue() {
        notices.due(LocalDateTime.now(agendaClock), PageRequest.of(0, 50)).forEach(this::process);
    }
    public void process(UUID id) {
        try {
            tx().executeWithoutResult(status -> {
                var bookingId = notices.findBookingId(id).orElse(null);
                if (bookingId == null) return;
                var booking = bookings.lockById(bookingId).orElseThrow();
                var task = notices.lockById(id).orElseThrow();
                if (task.isCompleted()) return;
                var client = booking.getClient();
                String phone = client.getUser().getPhone();
                if (phone != null && !phone.isBlank()) notifications.save(Notification.forClient(
                        client, task.getEventType(), phone, booking, agendaClock.instant()));
                if ("ONLINE_PAYMENT_REVIEW".equals(task.getEventType())) {
                    for (var admin : users.findByRole(Role.ADMIN, PageRequest.of(0, Integer.MAX_VALUE)).getContent()) {
                        if (admin.getPhone() != null && !admin.getPhone().isBlank())
                            notifications.save(Notification.forUser(admin, "LATE_APPROVED_PAYMENT",
                                    admin.getPhone(), booking, agendaClock.instant()));
                    }
                }
                task.complete();
            });
        } catch (RuntimeException exception) {
            log.warn("No se pudo preparar el aviso CU45 {}. La tarea sigue pendiente.", id, exception);
            try { tx().executeWithoutResult(status -> notices.lockById(id)
                    .ifPresent(task -> task.failed(LocalDateTime.now(agendaClock)))); }
            catch (RuntimeException unavailable) { log.warn("No se pudo registrar el reintento del aviso {}", id, unavailable); }
        }
    }
}
