package com.gestionesteticaintegral.notifications.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.Notification;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ClientRescheduleAdminNoticeService {
    private final BookingRepository bookings;
    private final UserRepository users;
    private final NotificationRepository notifications;
    private final PlatformTransactionManager transactions;
    private final Clock agendaClock;

    public boolean enqueue(UUID bookingId) {
        try {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                var booking = bookings.findById(bookingId).orElseThrow();
                var admins = users.findByRole(Role.ADMIN, PageRequest.of(0, Integer.MAX_VALUE)).getContent();
                for (var admin : admins) {
                    if (admin.getPhone() == null || admin.getPhone().isBlank()) {
                        continue;
                    }
                    notifications.save(Notification.forUser(
                            admin, "CLIENT_BOOKING_RESCHEDULED", admin.getPhone(), booking, agendaClock.instant()));
                }
            });
            return true;
        } catch (RuntimeException exception) {
            log.warn("La reserva {} se reprogramó, pero no se pudo avisar al panel", bookingId, exception);
            return false;
        }
    }
}
