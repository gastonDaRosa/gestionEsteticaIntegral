package com.gestionesteticaintegral.bookings.event;

import java.util.UUID;

public record CashBookingDecidedEvent(UUID bookingId, boolean approved) { }
