package com.gestionesteticaintegral.bookings.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record BookingPreviewResponse(UUID professionalServiceId, String serviceName, String professionalName,
        LocalDateTime startsAt, LocalDateTime endsAt, int durationMinutes,
        BigDecimal price, BigDecimal deposit) { }
