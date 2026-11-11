package com.gestionesteticaintegral.bookings.job;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.gestionesteticaintegral.bookings.service.BookingHoldExpirationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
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
