package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.BookingRequestResult;

import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/** Creates a pending payment booking and its temporary hold in one transaction. */
@Service
@RequiredArgsConstructor
public class BookingRequestService {
    private final ClientRepository clients;
    private final BookingRepository bookings;
    private final ProfessionalServiceRepository offerings;
    private final AgendaService agenda;
    private final BankTransferSettingsService transferSettings;
    private final Clock agendaClock;

    @Value("${app.business-rules.online-or-transfer-hold-hours:12}")
    private int onlineOrTransferHoldHours;
    @Value("${app.business-rules.cash-approval-hold-hours:24}")
    private int cashApprovalHoldHours;

    /** The controller must obtain clientId from the authenticated account. */

    @Transactional
    public BookingRequestResult request(BookingRequestCommand command) {
        if (command == null || command.clientId() == null || command.professionalServiceId() == null
                || command.startsAt() == null || command.paymentMethod() == null
                || command.requestKey() == null) {
            throw new BusinessRuleException("INVALID_BOOKING_REQUEST", "Faltan datos para solicitar la reserva");
        }
        var bankSettings = command.paymentMethod() == PaymentMethod.BANK_TRANSFER
                ? transferSettings.configuredEntity() : null;

        // Lock the client before the idempotency lookup: concurrent retries share this row.
        var client = clients.lockById(command.clientId())
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado"));
        if (client.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("CLIENT_INACTIVE", "La cuenta no puede solicitar reservas");
        }

        String signature = signature(command);
        var previous = bookings.findByClientAndRequestKey(client.getId(), command.requestKey());
        if (previous.isPresent()) {
            if (!Objects.equals(previous.get().getRequestSignature(), signature)) {
                throw new ConflictException("IDEMPOTENCY_KEY_REUSED",
                        "La clave de solicitud ya se usó para una reserva diferente");
            }
            return BookingRequestResult.from(previous.get());
        }

        var offering = offerings.findById(command.professionalServiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Tratamiento y profesional no disponibles"));
        var treatment = offering.getTreatmentService();
        if (command.paymentMethod() == PaymentMethod.MERCADO_PAGO
                && treatment.getCurrentPrice().signum() <= 0) {
            throw new BusinessRuleException("INVALID_ONLINE_AMOUNT",
                    "El tratamiento debe tener un precio positivo para pagar con Mercado Pago");
        }
        var endsAt = command.startsAt().plusMinutes(treatment.getDurationMinutes());

        // This pessimistic lock is held until the booking insert commits or rolls back.
        agenda.requireAvailableForBooking(offering.getId(), command.startsAt(), endsAt);

        var now = LocalDateTime.now(agendaClock).truncatedTo(ChronoUnit.MICROS);
        int holdHours = command.paymentMethod() == PaymentMethod.CASH
                ? cashApprovalHoldHours : onlineOrTransferHoldHours;
        if (holdHours <= 0) {
            throw new BusinessRuleException("INVALID_HOLD_CONFIG", "El plazo de retención no está configurado");
        }
        var heldUntil = now.plusHours(holdHours);
        if (heldUntil.isAfter(command.startsAt())) heldUntil = command.startsAt();

        var booking = Booking.requestWithPayment(client, offering, command.startsAt(), endsAt,
                heldUntil, treatment.getCurrentPrice(), treatment.getCurrentDeposit(),
                command.paymentMethod(), command.requestKey(), signature, now);
        if (bankSettings != null) booking.captureTransferDetails(bankSettings);
        return BookingRequestResult.from(bookings.saveAndFlush(booking));
    }

    private static String signature(BookingRequestCommand command) {
        return command.professionalServiceId() + "|" + command.startsAt() + "|" + command.paymentMethod();
    }
}
