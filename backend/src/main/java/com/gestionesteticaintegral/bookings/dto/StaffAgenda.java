package com.gestionesteticaintegral.bookings.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentStatus;

public record StaffAgenda(LocalDate from, LocalDate through, List<Entry> bookings,
        List<Slot> slots, List<LocalDate> specialDays, List<ServiceFilter> services, Instant nextHoldExpiry) {
    public record Entry(StaffBookingPending booking, BookingStatus status, boolean held) { }

    public record Slot(SlotType type, LocalDateTime startsAt, LocalDateTime endsAt,
            String professionalName, String description) { }

    public enum SlotType { AVAILABLE, BLOCKED }

    public record ServiceFilter(UUID id, String name) { }

    public record Detail(Entry entry, PaymentStatus paymentStatus, boolean usesVoucher, Instant holdExpiresAt,
            boolean canCancel, boolean canReschedule, boolean canResolvePending) { }
}
