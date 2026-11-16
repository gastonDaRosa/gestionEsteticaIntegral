package com.gestionesteticaintegral.bookings.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentChoice;

public record BookingRequestCommand(UUID clientId, UUID professionalServiceId,
        LocalDateTime startsAt, PaymentMethod paymentMethod, UUID requestKey,
        PaymentChoice paymentChoice, Long conditionsVersion, Long settingsVersion, String bankAccountId) {
    public BookingRequestCommand(UUID clientId, UUID professionalServiceId, LocalDateTime startsAt,
            PaymentMethod method, UUID requestKey, PaymentChoice choice, Long conditionsVersion) {
        this(clientId, professionalServiceId, startsAt, method, requestKey, choice, conditionsVersion, null, null);
    }
    public BookingRequestCommand(UUID clientId, UUID professionalServiceId, LocalDateTime startsAt,
            PaymentMethod method, UUID requestKey) {
        this(clientId, professionalServiceId, startsAt, method, requestKey, null, null, null, null);
    }
}
