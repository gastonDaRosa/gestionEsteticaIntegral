package com.gestionesteticaintegral.notifications.service;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.event.TransactionalEventListener;
import com.gestionesteticaintegral.payments.event.LateOnlinePaymentEvent;
import com.gestionesteticaintegral.domain.Notification;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class LateOnlinePaymentNotificationService {
    private final BookingRepository bookings;
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final PlatformTransactionManager transactionManager;
    private final Clock agendaClock;

    @TransactionalEventListener
    public void afterPaymentCommitted(LateOnlinePaymentEvent event) {
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            transaction.executeWithoutResult(status -> {
                // Serialize duplicate reconciliation notices without changing payment state.
                var booking = bookings.lockById(event.bookingId()).orElseThrow();
                for (var admin : users.findByRole(Role.ADMIN, Pageable.unpaged()).getContent()) {
                    if (admin.getPhone() != null && !admin.getPhone().isBlank()
                            && !notifications.existsByUserIdAndBookingIdAndEventType(
                                admin.getId(), booking.getId(), "LATE_APPROVED_PAYMENT")) {
                        notifications.save(Notification.forUser(admin, "LATE_APPROVED_PAYMENT",
                                admin.getPhone(), booking, agendaClock.instant()));
                    }
                }
            });
        } catch (RuntimeException exception) {
            // The incident is already committed and visible in the administration panel.
            log.warn("No se pudo notificar el pago tardio de la reserva {}. Reintentar mediante conciliacion.",
                    event.bookingId(), exception);
        }
    }
}
