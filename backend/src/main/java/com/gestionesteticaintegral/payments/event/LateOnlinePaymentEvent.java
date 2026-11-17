package com.gestionesteticaintegral.payments.event;

import java.util.UUID;

public record LateOnlinePaymentEvent(UUID bookingId) { }
