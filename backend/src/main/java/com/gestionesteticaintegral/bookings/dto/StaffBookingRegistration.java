package com.gestionesteticaintegral.bookings.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentStatus;

import jakarta.validation.constraints.NotNull;

public final class StaffBookingRegistration {
    private StaffBookingRegistration() { }

    public record Offering(UUID id, String serviceName, String professionalName) { }

    public record Preview(String clientName, Offering offering, LocalDateTime startsAt, LocalDateTime endsAt,
            BigDecimal price, BigDecimal requiredPayment, String serviceConditions, long conditionsVersion) { }

    public record Request(@NotNull UUID clientId, @NotNull UUID offeringId, @NotNull LocalDateTime startsAt,
            @NotNull Long conditionsVersion, @NotNull UUID requestKey, boolean cashReceived) { }

    public record Result(UUID bookingId, LocalDateTime startsAt, BookingStatus status, PaymentStatus paymentStatus) { }
}
