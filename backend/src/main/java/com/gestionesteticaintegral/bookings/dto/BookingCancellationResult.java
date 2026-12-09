package com.gestionesteticaintegral.bookings.dto;

public record BookingCancellationResult(BookingQueryDetails booking, boolean noticeQueued) { }
