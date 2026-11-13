package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.repository.BookingRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingHoldExpirationService {
    static final List<BookingStatus> EXPIRABLE = List.of(BookingStatus.PENDING_PAYMENT,
            BookingStatus.PENDING_TRANSFER_VALIDATION, BookingStatus.PENDING_CASH_APPROVAL, BookingStatus.PENDING_ADMIN_APPROVAL);

    private final BookingRepository bookings;
    private final Clock agendaClock;

    @Transactional
    public int expireDueHolds() {
        var now = LocalDateTime.now(agendaClock);
        var expired = bookings.lockExpiredHolds(now, EXPIRABLE);
        expired.forEach(b -> b.expire(now));
        return expired.size();
    }
}
