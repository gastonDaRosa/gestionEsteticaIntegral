package com.gestionesteticaintegral.bookings.dto;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.UUID;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;

public record StaffBookingPending(UUID bookingId, UUID professionalId, String professionalName,
        String clientName, String serviceName, LocalDateTime startsAt,
        LocalDateTime endsAt, LocalDateTime heldUntil, BookingStatus status,
        PaymentMethod paymentMethod, UUID proofId, BigDecimal requestedPaymentAmount) {
    public static StaffBookingPending from(Booking booking, UUID proofId) {
        var professional = booking.getProfessionalService().getProfessional();
        var client = booking.getClient();
        return new StaffBookingPending(booking.getId(), professional.getId(), professional.getName(),
                client.getFirstName() + " " + (client.getLastName() == null ? "" : client.getLastName()),
                booking.getProfessionalService().getTreatmentService().getName(),
                booking.getStartsAt(), booking.getEndsAt(), booking.getHeldUntil(), booking.getStatus(),
                booking.getPaymentMethod(), proofId, booking.getRequestedPaymentAmount());
    }
}
