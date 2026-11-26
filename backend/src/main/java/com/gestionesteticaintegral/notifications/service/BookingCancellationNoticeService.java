package com.gestionesteticaintegral.notifications.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Notification;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingCancellationNoticeService {
    private final BookingRepository bookings;
    private final NotificationRepository notifications;
    private final PlatformTransactionManager transactions;
    private final Clock agendaClock;

    /** Persiste el evento junto con la reserva. El envío queda fuera de la transacción. */
    public boolean recordAdministrativeCancellation(Booking booking) {
        var client = booking.getClient();
        var phone = client.getUser().getPhone();
        var destination = phone == null || phone.isBlank() ? null : phone.strip();
        notifications.save(Notification.forClient(client, "BOOKING_CANCELLED_BY_BUSINESS",
                destination, booking, agendaClock.instant()));
        if (destination == null) {
            log.warn("La reserva {} quedó cancelada con aviso pendiente de un teléfono de contacto", booking.getId());
        }
        return destination != null;
    }

    public boolean enqueue(UUID bookingId) {
        try {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                var booking = bookings.findById(bookingId).orElseThrow();
                var client = booking.getClient();
                var user = client.getUser();
                if (user == null || user.getPhone() == null || user.getPhone().isBlank()) {
                    throw new IllegalStateException("El cliente no tiene un teléfono registrado");
                }
                notifications.save(Notification.forClient(
                        client, "BOOKING_CANCELLED", user.getPhone(), booking, agendaClock.instant()));
            });
            return true;
        } catch (RuntimeException exception) {
            log.warn("La reserva {} se canceló, pero no se pudo registrar el aviso", bookingId, exception);
            return false;
        }
    }
}
