package com.gestionesteticaintegral.bookings.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;

public record BookingRequestResult(UUID bookingId, UUID professionalServiceId,
        LocalDateTime startsAt, LocalDateTime endsAt, BookingStatus status,
        LocalDateTime heldUntil, BigDecimal agreedPrice, BigDecimal agreedDeposit,
        PaymentMethod paymentMethod, BigDecimal requestedPaymentAmount) {
    public static BookingRequestResult from(Booking booking) {
        return new BookingRequestResult(booking.getId(), booking.getProfessionalService().getId(),
                booking.getStartsAt(), booking.getEndsAt(), booking.getStatus(),
                booking.getHeldUntil(), booking.getAgreedPrice(), booking.getAgreedDeposit(),
                booking.getPaymentMethod(), booking.getRequestedPaymentAmount());
    }
}
