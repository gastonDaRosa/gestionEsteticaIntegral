package com.gestionesteticaintegral.payments.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Value;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.MercadoPagoOrder;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentPurpose;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/** Persist the local intent before calling Mercado Pago so retries use the same key. */
@Service
@RequiredArgsConstructor
public class MercadoPagoCheckoutService {
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final MercadoPagoOrderRepository orders;
    private final MercadoPagoOrdersClient client;
    private final TransactionTemplate transactions;
    private final Clock agendaClock;

    @Value("${app.integrations.mercado-pago.currency:UYU}")
    private String currency;

    public record Checkout(UUID bookingId, String orderId, String checkoutUrl,
            BigDecimal amount, LocalDateTime heldUntil) { }

    private record Preparation(UUID bookingId, UUID localOrderId, UUID idempotencyKey,
            String serviceName, BigDecimal amount, LocalDateTime heldUntil,
            String externalOrderId, String checkoutUrl) {
        boolean ready() { return externalOrderId != null && checkoutUrl != null; }
        Checkout checkout() {
            return new Checkout(bookingId, externalOrderId, checkoutUrl, amount, heldUntil);
        }
    }

    public Checkout start(UUID userId, UUID bookingId) {
        var preparation = Objects.requireNonNull(transactions.execute(status -> prepare(userId, bookingId)));
        if (preparation.ready()) return preparation.checkout();

        Duration validity = Duration.between(LocalDateTime.now(agendaClock), preparation.heldUntil());
        if (validity.isNegative() || validity.isZero())
            throw expired();
        var created = client.create(new MercadoPagoOrdersClient.CreateOrder(
                preparation.bookingId(), preparation.idempotencyKey(),
                preparation.serviceName(), preparation.amount(), validity));

        var result = Objects.requireNonNull(transactions.execute(status -> {
            var order = orders.lockById(preparation.localOrderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Orden de pago no encontrada"));
            order.recordCheckout(created.id(), created.checkoutUrl());
            var booking = order.getBooking();
            return new Preparation(booking.getId(), order.getId(), order.getIdempotencyKey(),
                    booking.getProfessionalService().getTreatmentService().getName(),
                    order.getPayment().getAmount(), booking.getHeldUntil(),
                    order.getExternalOrderId(), order.getCheckoutUrl());
        }));
        // The remote Order may exist even if the local hold ended while the API call ran.
        // Keep it linked for a late-payment webhook, but do not send the buyer to checkout.
        if (result.heldUntil() == null || !LocalDateTime.now(agendaClock).isBefore(result.heldUntil()))
            throw expired();
        return result.checkout();
    }

    private Preparation prepare(UUID userId, UUID bookingId) {
        var booking = bookings.lockOwnedById(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        requirePayable(booking);
        var existing = orders.findByBookingId(bookingId);
        if (existing.isPresent()) return from(existing.get());
        if (payments.existsByBookingId(bookingId))
            throw new ConflictException("PAYMENT_ALREADY_EXISTS",
                    "La reserva ya tiene un pago asociado");

        var now = LocalDateTime.now(agendaClock).truncatedTo(ChronoUnit.MICROS);
        var payment = payments.saveAndFlush(Payment.forBooking(
                booking, booking.getRequestedPaymentAmount().compareTo(booking.getAgreedPrice()) < 0
                        ? PaymentPurpose.DEPOSIT : PaymentPurpose.FULL, booking.getRequestedPaymentAmount(), now));
        var order = orders.saveAndFlush(new MercadoPagoOrder(
                booking, payment, UUID.randomUUID(), currency, now));
        return from(order);
    }

    private Preparation from(MercadoPagoOrder order) {
        var booking = order.getBooking();
        return new Preparation(booking.getId(), order.getId(), order.getIdempotencyKey(),
                booking.getProfessionalService().getTreatmentService().getName(),
                order.getPayment().getAmount(), booking.getHeldUntil(),
                order.getExternalOrderId(), order.getCheckoutUrl());
    }

    private void requirePayable(Booking booking) {
        if (booking.getPaymentMethod() != PaymentMethod.MERCADO_PAGO)
            throw new BusinessRuleException("INVALID_PAYMENT_METHOD",
                    "Esta reserva no se paga mediante Mercado Pago");
        if (booking.getRequestedPaymentAmount().signum() <= 0)
            throw new BusinessRuleException("INVALID_ONLINE_AMOUNT",
                    "El importe de la reserva debe ser positivo");
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT
                || booking.getHeldUntil() == null
                || !LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil()))
            throw expired();
    }

    private static ConflictException expired() {
        return new ConflictException("BOOKING_HOLD_EXPIRED",
                "El plazo para pagar esta reserva ya venció");
    }
}
