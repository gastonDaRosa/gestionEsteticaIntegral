package com.gestionesteticaintegral.booking;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingQueryService {
    private final BookingRepository bookings;
    private final PaymentRepository payments;

    public record Details(UUID bookingId, String serviceName, String professionalName,
            LocalDateTime startsAt, LocalDateTime endsAt, BookingStatus status,
            LocalDateTime heldUntil, BigDecimal agreedPrice, BigDecimal agreedDeposit,
            PaymentMethod paymentMethod, TransferDetails transferDetails,
            PaymentStatus paymentStatus, String paymentStatusReason) {
        public record TransferDetails(String bankName, String accountHolder, String accountType,
                String accountNumber, String currency, String instructions) { }
        static Details from(Booking booking, Payment payment) {
            var transfer = booking.getTransferBankName() == null ? null :
                    new TransferDetails(booking.getTransferBankName(), booking.getTransferAccountHolder(),
                            booking.getTransferAccountType(), booking.getTransferAccountNumber(),
                            booking.getTransferCurrency(), booking.getTransferInstructions());
            return new Details(booking.getId(),
                    booking.getProfessionalService().getTreatmentService().getName(),
                    booking.getProfessionalService().getProfessional().getName(),
                    booking.getStartsAt(), booking.getEndsAt(), booking.getStatus(),
                    booking.getHeldUntil(), booking.getAgreedPrice(), booking.getAgreedDeposit(),
                    booking.getPaymentMethod(), transfer,
                    payment == null ? null : payment.getStatus(),
                    payment == null ? null : payment.getStatusReason());
        }
    }

    @Transactional(readOnly = true)
    public List<Details> mine(UUID userId) {
        var owned = bookings.findByOwner(userId);
        if (owned.isEmpty()) return List.of();
        Map<UUID, Payment> latest = payments.findByBookingIdIn(
                owned.stream().map(Booking::getId).toList()).stream()
                .sorted(Comparator.comparing(Payment::getCreatedAt).reversed())
                .collect(Collectors.toMap(payment -> payment.getBooking().getId(),
                        Function.identity(), (first, ignored) -> first));
        return owned.stream().map(booking -> Details.from(booking, latest.get(booking.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public Details mineById(UUID userId, UUID bookingId) {
        var booking = bookings.findOwnedById(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        var payment = payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .findFirst().orElse(null);
        return Details.from(booking, payment);
    }
}
