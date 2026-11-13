package com.gestionesteticaintegral.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class LoginAttemptTest {

    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private static final Duration LOCK = Duration.ofMinutes(15);

    @Test
    void locksAfterMaxConsecutiveFailures() {
        LoginAttempt attempt = LoginAttempt.start("ana@example.test", NOW);

        for (int i = 0; i < 4; i++) {
            attempt.registerFailure(NOW, 5, LOCK);
        }
        assertThat(attempt.isLockedAt(NOW)).isFalse();
        assertThat(attempt.getFailedCount()).isEqualTo(4);

        attempt.registerFailure(NOW, 5, LOCK);

        assertThat(attempt.isLockedAt(NOW)).isTrue();
        assertThat(attempt.getLockedUntil()).isEqualTo(NOW.plus(LOCK));
        // El contador vuelve a cero: al vencer el bloqueo hay otros 5 intentos.
        assertThat(attempt.getFailedCount()).isZero();
    }

    @Test
    void lockExpiresAfterLockDuration() {
        LoginAttempt attempt = LoginAttempt.start("ana@example.test", NOW);
        for (int i = 0; i < 5; i++) {
            attempt.registerFailure(NOW, 5, LOCK);
        }

        assertThat(attempt.isLockedAt(NOW.plus(LOCK).minusSeconds(1))).isTrue();
        assertThat(attempt.isLockedAt(NOW.plus(LOCK))).isFalse();
    }
}
