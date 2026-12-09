package com.gestionesteticaintegral.bookings.dto;

import jakarta.validation.constraints.Size;

public record CashBookingRejection(@Size(max = 500) String reason) { }
