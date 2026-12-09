package com.gestionesteticaintegral.bookings.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;

public final class CancellationPolicy {
    private static final long MINIMUM_NOTICE_HOURS = 24;
    private static final Set<BookingStatus> CLIENT_CANCELLABLE = EnumSet.of(
        BookingStatus.PENDING_PAYMENT, BookingStatus.PENDING_TRANSFER_VALIDATION,
        BookingStatus.PENDING_CASH_APPROVAL, BookingStatus.PENDING_ADMIN_APPROVAL, BookingStatus.CONFIRMED);

    private CancellationPolicy(){}

    public static boolean isCancellableByStaff(Booking booking, LocalDateTime now) {
        return CLIENT_CANCELLABLE.contains(booking.getStatus()) && booking.getStartsAt().isAfter(now)
                && (booking.getStatus() == BookingStatus.CONFIRMED
                        || booking.getHeldUntil() != null && booking.getHeldUntil().isAfter(now));
    }

    /** CU14 RN1: la clienta puede cancelar sola si faltan 24 horas o más para el turno. */
    public static boolean allowsSelfService(LocalDateTime startsAt, LocalDateTime now) {
        return !now.plusHours(MINIMUM_NOTICE_HOURS).isAfter(startsAt);
    }

    public static boolean isCancellableByClient(BookingStatus status) {
        return CLIENT_CANCELLABLE.contains(status);
    }
}
