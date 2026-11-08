package com.gestionesteticaintegral.booking;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.repository.BookingRepository;

import lombok.RequiredArgsConstructor;

/** Releases pending slots at their stored deadline without losing their payment history. */
@Service
@RequiredArgsConstructor
public class BookingHoldExpiryService {
    private static final List<BookingStatus> PENDING = List.of(
            BookingStatus.PENDING_PAYMENT, BookingStatus.PENDING_TRANSFER_VALIDATION,
            BookingStatus.PENDING_CASH_APPROVAL);
    private final BookingRepository bookings;
    private final Clock agendaClock;

    @Scheduled(fixedDelayString = "${app.business-rules.hold-expiry-check-ms:30000}")
    @Transactional
    public void expireDue() {
        var now = LocalDateTime.now(agendaClock);
        for (var id : bookings.findExpiredHoldIds(now, PENDING)) {
            bookings.lockById(id).ifPresent(booking -> {
                if (PENDING.contains(booking.getStatus()) && booking.getHeldUntil() != null
                        && !now.isBefore(booking.getHeldUntil())) booking.expire(now);
            });
        }
    }
}
