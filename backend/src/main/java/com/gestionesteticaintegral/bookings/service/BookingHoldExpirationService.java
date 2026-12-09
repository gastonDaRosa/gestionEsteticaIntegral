package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.payments.service.MercadoPagoCancellationRequests;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingHoldExpirationService {
    static final List<BookingStatus> EXPIRABLE = List.of(BookingStatus.PENDING_PAYMENT,
            BookingStatus.PENDING_TRANSFER_VALIDATION, BookingStatus.PENDING_CASH_APPROVAL, BookingStatus.PENDING_ADMIN_APPROVAL);

    private final AuditLogRepository auditLogs;
    private final BookingRepository bookings;
    private final Clock agendaClock;
    private final TransactionTemplate transactions;
    private final MercadoPagoCancellationRequests mercadoPagoCancellations;

    public int expireDueHolds() {
        var now = LocalDateTime.now(agendaClock);
        int count = 0;
        for (var id : bookings.findExpiredHoldIds(now, EXPIRABLE)) {
            try {
                if (Boolean.TRUE.equals(transactions.execute(status -> expireOne(id, now)))) count++;
            } catch (RuntimeException e) {
                log.warn("Could not expire booking hold {}", id, e);
            }
        }
        return count;
    }

    private boolean expireOne(UUID id, LocalDateTime now) {
        var booking = bookings.lockById(id).orElse(null);
        if (booking == null || !EXPIRABLE.contains(booking.getStatus())
                || booking.getHeldUntil() == null || booking.getHeldUntil().isAfter(now)) {
            return false;   // A1: otro proceso ya la resolvió
        }
        var previous = booking.getStatus().name();
        booking.expire(now);
        mercadoPagoCancellations.requestFor(booking.getId(), now);

        auditLogs.save(new AuditLog(null, "Booking:EXPIRE", booking.getId(),
                previous, booking.getStatus().name(), agendaClock.instant()));
        return true;
    }
}
