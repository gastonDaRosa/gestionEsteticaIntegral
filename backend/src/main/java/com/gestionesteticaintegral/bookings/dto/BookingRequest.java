package com.gestionesteticaintegral.bookings.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.gestionesteticaintegral.domain.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public record BookingRequest(
        @NotNull UUID professionalServiceId,
        @NotNull LocalDateTime startsAt,
        @NotNull PaymentMethod paymentMethod) { }
