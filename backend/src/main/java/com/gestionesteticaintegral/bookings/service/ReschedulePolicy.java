package com.gestionesteticaintegral.bookings.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;

public final class ReschedulePolicy {

    private static final Set<BookingStatus> CLIENT_RESCHEDULABLE = EnumSet.of(
        BookingStatus.CONFIRMED, BookingStatus.PENDING_TRANSFER_VALIDATION);

    private ReschedulePolicy(){}

    public static boolean isReschedulableByClient(BookingStatus status) {
        return CLIENT_RESCHEDULABLE.contains(status);
    }

    public static boolean hasRescheduleLeft(int clientRescheduleCount) {
        return clientRescheduleCount < Booking.MAX_CLIENT_RESCHEDULES;
    }

    public static boolean allowsSelfService(LocalDateTime startsAt, LocalDateTime now) {
        return CancellationPolicy.allowsSelfService(startsAt, now);
    }
}
