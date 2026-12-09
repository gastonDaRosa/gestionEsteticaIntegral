package com.gestionesteticaintegral.bookings.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.PaymentContinuationStatus;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;

public record BookingQueryDetails(UUID bookingId, String serviceName, String professionalName,
        LocalDateTime startsAt, LocalDateTime endsAt, BookingStatus status,
        LocalDateTime heldUntil, BigDecimal agreedPrice, BigDecimal agreedDeposit,
        PaymentMethod paymentMethod, TransferDetails transferDetails, BigDecimal requestedPaymentAmount,
        PaymentStatus paymentStatus, String paymentStatusReason, UUID serviceId, PaymentContinuationStatus paymentContinuationStatus,
        List<TransferProofSummary> transferProofs, int clientRescheduleCount) {
    public record TransferDetails(String bankName, String accountHolder, String accountType,
            String accountNumber, String currency, String instructions) { }
    public static BookingQueryDetails from(Booking booking, Payment payment) {
        return from(booking, payment, null);
    }
    /** Sin comprobantes: el listado de reservas no los incluye (transferProofs queda en null). */
    public static BookingQueryDetails from(Booking booking, Payment payment, PaymentContinuationStatus continuation) {
        return from(booking, payment, continuation, null);
    }

    /** Con los comprobantes de transferencia de la reserva, para el detalle de la clienta. */
    public static BookingQueryDetails from(Booking booking, Payment payment, PaymentContinuationStatus continuation,
            List<TransferProofSummary> transferProofs) {
        var transfer = booking.getTransferBankName() == null ? null :
                new TransferDetails(booking.getTransferBankName(), booking.getTransferAccountHolder(),
                        booking.getTransferAccountType(), booking.getTransferAccountNumber(),
                        booking.getTransferCurrency(), booking.getTransferInstructions());
        return new BookingQueryDetails(booking.getId(),
                booking.getProfessionalService().getTreatmentService().getName(),
                booking.getProfessionalService().getProfessional().getName(),
                booking.getStartsAt(), booking.getEndsAt(), booking.getStatus(),
                booking.getHeldUntil(), booking.getAgreedPrice(), booking.getAgreedDeposit(),
                booking.getPaymentMethod(), transfer, booking.getRequestedPaymentAmount(),
                payment == null ? null : payment.getStatus(),
                payment == null ? null : payment.getStatusReason(),
                booking.getProfessionalService().getTreatmentService().getId(), continuation,
                transferProofs == null ? null : List.copyOf(transferProofs), booking.getClientRescheduleCount());
    }
}
