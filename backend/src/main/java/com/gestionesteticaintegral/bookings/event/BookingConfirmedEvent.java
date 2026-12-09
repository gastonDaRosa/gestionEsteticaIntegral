package com.gestionesteticaintegral.bookings.event;

import java.util.UUID;

import com.gestionesteticaintegral.domain.ConfirmationSource;

public record BookingConfirmedEvent(UUID bookingId, ConfirmationSource source) {

}
