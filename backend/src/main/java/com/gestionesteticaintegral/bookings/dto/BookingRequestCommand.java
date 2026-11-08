package com.gestionesteticaintegral.bookings.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.gestionesteticaintegral.domain.PaymentMethod;

public record BookingRequestCommand(UUID clientId, UUID professionalServiceId,
        LocalDateTime startsAt, PaymentMethod paymentMethod, UUID requestKey) { }
