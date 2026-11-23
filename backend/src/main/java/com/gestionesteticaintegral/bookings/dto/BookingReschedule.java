package com.gestionesteticaintegral.bookings.dto;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.NotNull;

public final class BookingReschedule {
    private BookingReschedule() { }

    public record Request(@NotNull LocalDateTime expectedStartsAt, @NotNull LocalDateTime startsAt) { }

    public record Options(StaffBookingPending booking, List<LocalDateTime> starts) { }

    public record Result(StaffBookingPending booking, boolean noticeQueued) { }
}
