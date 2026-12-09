package com.gestionesteticaintegral.bookings.dto;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;

/**
 * Reserva vista por el personal.
 *
 * @param proofId comprobante que espera la revisión de ADMIN, si lo hay: es el que se aprueba o rechaza.
 * @param proofs todos los comprobantes de la reserva, en cualquier estado de revisión y del más antiguo
 *               al más nuevo, para consultarlos antes o después de revisarlos.
 * @param cashHistory reservas previas e inasistencias de la clienta, solo en solicitudes en efectivo pendientes.
 */
public record StaffBookingPending(UUID bookingId, UUID professionalId, String professionalName,
        String clientName, String serviceName, LocalDateTime startsAt,
        LocalDateTime endsAt, LocalDateTime heldUntil, BookingStatus status,
        PaymentMethod paymentMethod, UUID proofId, BigDecimal requestedPaymentAmount,
        List<TransferProofSummary> proofs, CashHistory cashHistory) {
    /** Historial de la clienta con el profesional, solo para decidir solicitudes en efectivo. */
    public record CashHistory(long previousBookings, long noShows) { }

    public static StaffBookingPending from(Booking booking, UUID proofId, List<TransferProofSummary> proofs) {
        return from(booking, proofId, proofs, null);
    }

    public static StaffBookingPending from(Booking booking, UUID proofId, List<TransferProofSummary> proofs,
            CashHistory cashHistory) {
        var professional = booking.getProfessionalService().getProfessional();
        var client = booking.getClient();
        return new StaffBookingPending(booking.getId(), professional.getId(), professional.getName(),
                client.getFirstName() + " " + (client.getLastName() == null ? "" : client.getLastName()),
                booking.getProfessionalService().getTreatmentService().getName(),
                booking.getStartsAt(), booking.getEndsAt(), booking.getHeldUntil(), booking.getStatus(),
                booking.getPaymentMethod(), proofId, booking.getRequestedPaymentAmount(), List.copyOf(proofs), cashHistory);
    }
}
