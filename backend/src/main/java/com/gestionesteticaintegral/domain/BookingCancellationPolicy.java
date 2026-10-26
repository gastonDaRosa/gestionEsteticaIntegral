package com.gestionesteticaintegral.domain;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/** Pure policy; the application service supplies the prior treatment history. */
public final class BookingCancellationPolicy {
    public enum Initiator { CLIENT, PROFESSIONAL, ADMINISTRATIVE, EMERGENCY_BLOCK }
    public enum VoucherSessionEffect { RELEASE, CONSUME }

    private BookingCancellationPolicy() { }

    public static VoucherSessionEffect decideVoucherSessionEffect(Booking booking,
            Initiator initiator, LocalDateTime cancelledAt,
            boolean priorClientCancellationWithoutAttendance,
            VoucherSessionEffect administrativeChoice) {
        Objects.requireNonNull(booking, "Booking is required");
        Objects.requireNonNull(initiator, "Cancellation initiator is required");
        Objects.requireNonNull(cancelledAt, "Cancellation time is required");
        return switch (initiator) {
            case PROFESSIONAL, EMERGENCY_BLOCK -> VoucherSessionEffect.RELEASE;
            case ADMINISTRATIVE -> Objects.requireNonNull(administrativeChoice,
                    "An administrative cancellation must choose its session effect");
            case CLIENT -> {
                Duration notice = Duration.between(cancelledAt, booking.getStartsAt());
                yield notice.compareTo(Duration.ofHours(24)) < 0
                        || priorClientCancellationWithoutAttendance
                        ? VoucherSessionEffect.CONSUME : VoucherSessionEffect.RELEASE;
            }
        };
    }
}
