package com.gestionesteticaintegral.bookings.job;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import com.gestionesteticaintegral.bookings.service.BookingHoldExpirationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@ConditionalOnProperty(prefix = "app.business-rules", name = "hold-expiration-enabled",
        havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class BookingHoldExpirationJob {
    private final BookingHoldExpirationService service;

    @Scheduled(fixedDelayString = "${app.business-rules.hold-expiration-interval:PT1M}")
    public void run() {
        var expired = service.expireDueHolds();
        if (expired > 0) {
            log.info("Expired {} booking holds", expired);
        }
    }
}
