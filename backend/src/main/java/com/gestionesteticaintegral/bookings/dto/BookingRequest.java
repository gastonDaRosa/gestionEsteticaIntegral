package com.gestionesteticaintegral.bookings.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentChoice;
import jakarta.validation.constraints.NotNull;

public record BookingRequest(
        @NotNull UUID professionalServiceId,
        @NotNull LocalDateTime startsAt,
        @NotNull PaymentMethod paymentMethod, PaymentChoice paymentChoice, Long conditionsVersion,
        Long settingsVersion, String bankAccountId) { }
