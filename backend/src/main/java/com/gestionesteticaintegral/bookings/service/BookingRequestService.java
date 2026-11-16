package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.BookingRequestResult;

import com.gestionesteticaintegral.payments.service.MercadoPagoOrdersClient;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentChoice;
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
    private final com.gestionesteticaintegral.payments.service.PaymentSettingsService paymentSettings;
    private final MercadoPagoOrdersClient mercadoPago;
    private final Clock agendaClock;
    private final jakarta.persistence.EntityManager entities;

    /** The controller must obtain clientId from the authenticated account. */

    @Transactional
    public BookingRequestResult request(BookingRequestCommand command) {
        if (command == null || command.clientId() == null || command.professionalServiceId() == null
                || command.startsAt() == null || command.paymentMethod() == null
                || command.requestKey() == null) {
            throw new BusinessRuleException("INVALID_BOOKING_REQUEST", "Faltan datos para solicitar la reserva");
        }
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
        // Lock and refresh the price/policy together until this request commits.
        entities.refresh(treatment, jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        if (command.conditionsVersion() != null && command.conditionsVersion() != treatment.getVersion())
            throw new ConflictException("PAYMENT_CONDITIONS_CHANGED", "Las condiciones cambiaron. Revisá el resumen actualizado");
        var global = paymentSettings.lockCurrent();
        if (command.settingsVersion() != null && command.settingsVersion() != global.getVersion())
            throw new ConflictException("PAYMENT_CONDITIONS_CHANGED", "Los medios o plazos cambiaron. Revisá el resumen actualizado");
        var conditions = treatment.getPaymentConditions();
        var choice = command.paymentChoice() == null ? PaymentChoice.DEPOSIT : command.paymentChoice();
        var amount = choice == PaymentChoice.FULL ? treatment.getCurrentPrice()
                : conditions.requiredAmount(treatment.getCurrentPrice());
        if (command.paymentMethod() == PaymentMethod.MERCADO_PAGO
                && treatment.getCurrentPrice().signum() <= 0) {
            throw new BusinessRuleException("INVALID_ONLINE_AMOUNT",
                    "El tratamiento debe tener un precio positivo para pagar con Mercado Pago");
        }
        if (command.paymentMethod() == PaymentMethod.MERCADO_PAGO && !mercadoPago.isConfigured())
            throw new BusinessRuleException("MERCADO_PAGO_NOT_CONFIGURED",
                    "Mercado Pago no está configurado para recibir pagos");
        boolean allowed = switch (command.paymentMethod()) {
            case MERCADO_PAGO -> global.isMercadoPagoEnabled() && amount.signum() > 0;
            case BANK_TRANSFER -> global.isTransferEnabled() && amount.signum() > 0;
            case CASH -> global.isCashEnabled() && amount.signum() == 0 && treatment.getCurrentPrice().signum() > 0;
            case NO_UPFRONT -> amount.signum() == 0
                    && (treatment.getCurrentPrice().signum() == 0 || global.isCashEnabled());
        };
        if (!allowed)
            throw new BusinessRuleException("PAYMENT_METHOD_UNAVAILABLE", "El medio de pago no está habilitado para esta operación");
        com.gestionesteticaintegral.domain.BankTransferSettings bankSettings = null;
        if (command.paymentMethod() == PaymentMethod.BANK_TRANSFER) {
            var accounts = paymentSettings.accounts();
            bankSettings = accounts.stream().filter(account -> command.bankAccountId() == null
                    || account.getId().equals(command.bankAccountId())).findFirst().orElseThrow(() ->
                    new BusinessRuleException("BANK_TRANSFER_UNAVAILABLE", "La cuenta bancaria ya no está disponible"));
        }
        var endsAt = command.startsAt().plusMinutes(treatment.getDurationMinutes());

        // This pessimistic lock is held until the booking insert commits or rolls back.
        agenda.requireAvailableForBooking(offering.getId(), command.startsAt(), endsAt);

        var now = LocalDateTime.now(agendaClock).truncatedTo(ChronoUnit.MICROS);
        int holdHours = command.paymentMethod() == PaymentMethod.CASH || command.paymentMethod() == PaymentMethod.NO_UPFRONT
                ? global.getApprovalHoldHours() : global.getPaymentHoldHours();
        var heldUntil = now.plusHours(holdHours);
        if (heldUntil.isAfter(command.startsAt())) heldUntil = command.startsAt();

        var booking = Booking.requestWithPayment(client, offering, command.startsAt(), endsAt,
                heldUntil, treatment.getCurrentPrice(), treatment.getCurrentDeposit(),
                command.paymentMethod(), command.requestKey(), signature, now);
        if (bankSettings != null) booking.captureTransferDetails(bankSettings);
        booking.capturePaymentConditions(choice, amount, conditions.snapshot(treatment.getCurrentPrice(), global));
        return BookingRequestResult.from(bookings.saveAndFlush(booking));
    }

    private static String signature(BookingRequestCommand command) {
        String base = command.professionalServiceId() + "|" + command.startsAt() + "|" + command.paymentMethod();
        // Preserve signatures of requests made before CU21; new clients also bind their choice and preview version.
        String signature = command.paymentChoice() == null && command.conditionsVersion() == null ? base
                : base + "|" + command.paymentChoice() + "|" + command.conditionsVersion();
        return command.settingsVersion() == null && command.bankAccountId() == null ? signature
                : signature + "|" + command.settingsVersion() + "|" + command.bankAccountId();
    }
}
