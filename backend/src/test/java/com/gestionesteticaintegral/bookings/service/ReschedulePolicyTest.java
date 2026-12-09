package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.gestionesteticaintegral.domain.BookingStatus;

/** CU15: reglas de la reprogramación desde la web (precondiciones 2 a 4, E1 y E2). */
class ReschedulePolicyTest {
    private final LocalDateTime now = LocalDateTime.of(2035, 6, 10, 12, 0);

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = { "CONFIRMED", "PENDING_TRANSFER_VALIDATION" })
    void clientCanRescheduleConfirmedOrPendingValidationBookings(BookingStatus status) {
        assertThat(ReschedulePolicy.isReschedulableByClient(status)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, mode = EnumSource.Mode.EXCLUDE,
            names = { "CONFIRMED", "PENDING_TRANSFER_VALIDATION" })
    void clientCannotRescheduleOtherStates(BookingStatus status) {
        assertThat(ReschedulePolicy.isReschedulableByClient(status)).isFalse();
    }

    @Test void aBookingNeverRescheduledHasOneChangeLeft() {
        assertThat(ReschedulePolicy.hasRescheduleLeft(0)).isTrue();
    }

    @Test void aBookingAlreadyRescheduledHasNoChangesLeft() {
        assertThat(ReschedulePolicy.hasRescheduleLeft(1)).isFalse();
        assertThat(ReschedulePolicy.hasRescheduleLeft(2)).isFalse();
    }

    @Test void usesTheSameTwentyFourHourRuleAsCancelling() {
        assertThat(ReschedulePolicy.allowsSelfService(now.plusHours(24), now)).isTrue();
        assertThat(ReschedulePolicy.allowsSelfService(now.plusHours(24).minusMinutes(1), now)).isFalse();
    }
}
