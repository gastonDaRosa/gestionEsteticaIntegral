package com.gestionesteticaintegral.booking;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingQueryService {
    private final BookingRepository bookings;

    public record Details(UUID bookingId, String serviceName, String professionalName,
            LocalDateTime startsAt, LocalDateTime endsAt, BookingStatus status,
            LocalDateTime heldUntil, BigDecimal agreedPrice, BigDecimal agreedDeposit,
            PaymentMethod paymentMethod, TransferDetails transferDetails) {
        public record TransferDetails(String bankName, String accountHolder, String accountType,
                String accountNumber, String currency, String instructions) { }
        static Details from(Booking booking) {
            var transfer = booking.getTransferBankName() == null ? null :
                    new TransferDetails(booking.getTransferBankName(), booking.getTransferAccountHolder(),
                            booking.getTransferAccountType(), booking.getTransferAccountNumber(),
                            booking.getTransferCurrency(), booking.getTransferInstructions());
            return new Details(booking.getId(),
                    booking.getProfessionalService().getTreatmentService().getName(),
                    booking.getProfessionalService().getProfessional().getName(),
                    booking.getStartsAt(), booking.getEndsAt(), booking.getStatus(),
                    booking.getHeldUntil(), booking.getAgreedPrice(), booking.getAgreedDeposit(),
                    booking.getPaymentMethod(), transfer);
        }
    }

    @Transactional(readOnly = true)
    public List<Details> mine(UUID userId) {
        return bookings.findByOwner(userId).stream().map(Details::from).toList();
    }

    @Transactional(readOnly = true)
    public Details mineById(UUID userId, UUID bookingId) {
        return Details.from(bookings.findOwnedById(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada")));
    }
}
