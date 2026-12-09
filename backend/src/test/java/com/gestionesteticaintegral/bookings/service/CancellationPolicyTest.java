package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.gestionesteticaintegral.domain.BookingStatus;

/** CU14: reglas de la cancelación desde la web (RN1, E1 y E2). */
class CancellationPolicyTest {
    private final LocalDateTime now = LocalDateTime.of(2035, 6, 10, 12, 0);

    @Test void allowsCancellingWithExactlyTwentyFourHoursOfNotice() {
        assertThat(CancellationPolicy.allowsSelfService(now.plusHours(24), now)).isTrue();
    }

    @Test void rejectsCancellingOneMinuteInsideTheWindow() {
        assertThat(CancellationPolicy.allowsSelfService(now.plusHours(24).minusMinutes(1), now)).isFalse();
    }

    @Test void allowsCancellingWellInAdvance() {
        assertThat(CancellationPolicy.allowsSelfService(now.plusDays(3), now)).isTrue();
    }

    @Test void rejectsCancellingABookingThatAlreadyStarted() {
        assertThat(CancellationPolicy.allowsSelfService(now.minusHours(1), now)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = { "PENDING_PAYMENT", "PENDING_TRANSFER_VALIDATION",
            "PENDING_CASH_APPROVAL", "PENDING_ADMIN_APPROVAL", "CONFIRMED" })
    void clientCanCancelActiveBookings(BookingStatus status) {
        assertThat(CancellationPolicy.isCancellableByClient(status)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, mode = EnumSource.Mode.EXCLUDE, names = { "PENDING_PAYMENT",
            "PENDING_TRANSFER_VALIDATION", "PENDING_CASH_APPROVAL", "PENDING_ADMIN_APPROVAL", "CONFIRMED" })
    void clientCannotCancelFinishedOrPastBookings(BookingStatus status) {
        assertThat(CancellationPolicy.isCancellableByClient(status)).isFalse();
    }
}
