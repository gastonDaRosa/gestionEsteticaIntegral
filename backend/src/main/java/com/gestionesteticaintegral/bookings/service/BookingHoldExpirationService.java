package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingHoldExpirationService {
    static final List<BookingStatus> EXPIRABLE = List.of(BookingStatus.PENDING_PAYMENT,
            BookingStatus.PENDING_TRANSFER_VALIDATION, BookingStatus.PENDING_CASH_APPROVAL, BookingStatus.PENDING_ADMIN_APPROVAL);

    private final AuditLogRepository auditLogs;
    private final BookingRepository bookings;
    private final Clock agendaClock;

    @Transactional
    public int expireDueHolds() {
        var now = LocalDateTime.now(agendaClock);
        var expired = bookings.lockExpiredHolds(now, EXPIRABLE);
        for (var booking : expired) {
            var previous = booking.getStatus().name();
            booking.expire(now);

            auditLogs.save(new AuditLog(null, "Booking:EXPIRE", booking.getId(),
            previous, booking.getStatus().name(), agendaClock.instant()));
        }
        return expired.size();
    }
}
