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

import com.gestionesteticaintegral.payments.dto.MercadoPagoCheckoutResponse;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.MercadoPagoOrder;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentPurpose;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus;
import com.gestionesteticaintegral.payments.dto.OnlinePaymentHistoryResponse;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/** Guarda el intento local antes de llamar a Mercado Pago para que los reintentos utilicen la misma clave. */
@Service
@RequiredArgsConstructor
public class MercadoPagoCheckoutService {
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final MercadoPagoOrderRepository orders;
    private final MercadoPagoOrdersClient client;
    private final TransactionTemplate transactions;
    private final Clock agendaClock;
    private final AccessIdentityRepository identities;
    private final MercadoPagoOrderRequests requests;

    @Value("${app.integrations.mercado-pago.currency:UYU}")
    private String currency;

    /** requestBody es la solicitud guardada del intento; null solo en intentos anteriores a la V19. */
    private record Preparation(UUID bookingId, UUID localOrderId, UUID idempotencyKey,
            BigDecimal amount, LocalDateTime heldUntil, String externalOrderId, String checkoutUrl,
            boolean payable, String requestBody) {
        boolean ready() { return externalOrderId != null && checkoutUrl != null; }
        MercadoPagoCheckoutResponse checkout() {
            return new MercadoPagoCheckoutResponse(bookingId, externalOrderId, checkoutUrl, amount, heldUntil);
        }
    }

    public MercadoPagoCheckoutResponse start(UUID userId, UUID bookingId) {
        var preparation = Objects.requireNonNull(transactions.execute(status -> prepare(userId, bookingId)));
        if (preparation.ready()) return preparation.checkout();

        if (!LocalDateTime.now(agendaClock).isBefore(preparation.heldUntil())) throw expired();
        // Mismo cuerpo y misma clave en cada reintento: se usan los guardados, nunca se rearman.
        String requestBody = preparation.requestBody() != null ? preparation.requestBody()
                : Objects.requireNonNull(transactions.execute(status -> earlierAttemptRequest(preparation.localOrderId())));
        final MercadoPagoOrdersClient.CreatedOrder created;
        try {
            created = client.create(new MercadoPagoOrdersClient.CreateOrder(preparation.idempotencyKey(), requestBody));
        } catch (RuntimeException exception) {
            transactions.executeWithoutResult(status -> {
                var order = orders.lockById(preparation.localOrderId()).orElseThrow();
                if (!order.isReady()) order.recordStatus(
                        exception instanceof BusinessRuleException
                            ? OnlinePaymentAttemptStatus.TECHNICAL_ERROR : OnlinePaymentAttemptStatus.OUTCOME_UNKNOWN,
                        "No se pudo completar el inicio. Se conserva el mismo intento para recuperarlo.");
            });
            throw exception;
        }

        var result = Objects.requireNonNull(transactions.execute(status -> {
            var order = orders.lockById(preparation.localOrderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Orden de pago no encontrada"));
            order.recordCheckout(created.id(), created.checkoutUrl());
            var linked = from(order);
            // La reserva pudo vencer o cancelarse mientras se creaba la orden remota: se pide cancelarla.
            if (!linked.payable()) order.requestCancellation(LocalDateTime.now(agendaClock));
            return linked;
        }));
        // La Order remota puede existir aunque la retención local haya terminado durante la llamada a la API.
        // Conserva la vinculación para procesar un webhook de pago tardío, sin redirigir al cliente al checkout.
        if (!result.payable() || result.heldUntil() == null || !LocalDateTime.now(agendaClock).isBefore(result.heldUntil()))
            throw expired();
        return result.checkout();
    }

    private Preparation prepare(UUID userId, UUID bookingId) {
        var booking = bookings.lockOwnedById(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        if (payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream().anyMatch(p ->
                p.getStatus() == PaymentStatus.APPROVED || p.getStatus() == PaymentStatus.APPROVED_BUT_BLOCKED
                || p.getStatus() == PaymentStatus.REFUNDED || p.getStatus() == PaymentStatus.COMPENSATED))
            throw new ConflictException("PAYMENT_ALREADY_APPROVED", "Esta reserva ya tiene un pago aprobado");
        requirePayable(booking);
        var history = orders.findAllByBookingIdOrderByAttemptNumberDesc(bookingId);
        if (payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .anyMatch(p -> p.getStatus() != PaymentStatus.REJECTED
                        && history.stream().noneMatch(o -> o.getPayment().getId().equals(p.getId()))))
            throw new ConflictException("PAYMENT_ALREADY_EXISTS", "La reserva ya tiene un pago asociado");
        if (history.stream().anyMatch(o -> o.getAttemptStatus() == OnlinePaymentAttemptStatus.APPROVED))
            throw new ConflictException("PAYMENT_ALREADY_APPROVED", "Esta reserva ya tiene un pago aprobado");
        var active = history.stream().filter(o -> o.getAttemptStatus().isActive()).findFirst();
        if (active.isPresent()) {
            var order = active.get();
            if (order.getAttemptStatus() == OnlinePaymentAttemptStatus.PROCESSING)
                throw new ConflictException("PAYMENT_PROCESSING", "Existe un pago en procesamiento. Consulta su estado antes de reintentar.");
            return from(order);
        }

        var now = LocalDateTime.now(agendaClock).truncatedTo(ChronoUnit.MICROS);
        var payment = payments.saveAndFlush(Payment.forBooking(
                booking, booking.getRequestedPaymentAmount().compareTo(booking.getAgreedPrice()) < 0
                        ? PaymentPurpose.DEPOSIT : PaymentPurpose.FULL, booking.getRequestedPaymentAmount(), now));
        var order = new MercadoPagoOrder(booking, payment, UUID.randomUUID(),
                history.isEmpty() ? currency : history.getFirst().getCurrency(), now);
        order.assignNumber(history.size() + 1);
        // La solicitud se arma con los datos de este momento y queda guardada con la clave en este mismo
        // commit, antes de llamar a Mercado Pago. Si no se puede guardar, no se envía nada.
        order.fixRequestBody(requests.body(orderRequest(order)));
        orders.saveAndFlush(order);
        return from(order);
    }

    /** Lo que se cobra en el intento, con los datos actuales de la reserva y del cliente. */
    private MercadoPagoOrdersClient.OrderRequest orderRequest(MercadoPagoOrder order) {
        var booking = order.getBooking();
        return new MercadoPagoOrdersClient.OrderRequest(booking.getId(), order.getConcept(), order.getAmount(),
                Duration.between(order.getCreatedAt(), order.getExpiresAt()), description(order),
                booking.getProfessionalService().getTreatmentService().getId().toString(), buyer(booking));
    }

    /**
     * Intento creado antes de guardar la solicitud (V19). Solo se arma su primera solicitud si consta que nunca
     * llegó a Mercado Pago (TECHNICAL_ERROR: falló antes de la llamada HTTP). Si quedó PREPARING u
     * OUTCOME_UNKNOWN, pudo enviarse con otros datos: no se inventa ese contenido ni se cambia la clave.
     */
    private String earlierAttemptRequest(UUID localOrderId) {
        var order = orders.lockById(localOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("Orden de pago no encontrada"));
        if (order.getRequestBody() != null) return order.getRequestBody();
        if (order.getAttemptStatus() != OnlinePaymentAttemptStatus.TECHNICAL_ERROR)
            throw new ConflictException("PAYMENT_ATTEMPT_UNRECOVERABLE",
                    "No podemos retomar este pago de forma segura. Comunicate con la estética para resolverlo.");
        order.fixRequestBody(requests.body(orderRequest(order)));
        return order.getRequestBody();
    }

    private Preparation from(MercadoPagoOrder order) {
        var booking = order.getBooking();
        return new Preparation(booking.getId(), order.getId(), order.getIdempotencyKey(),
                order.getAmount(), order.getExpiresAt(), order.getExternalOrderId(), order.getCheckoutUrl(),
                booking.getStatus() == BookingStatus.PENDING_PAYMENT && booking.getHeldUntil() != null
                    && LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil()),
                order.getRequestBody());
    }

    private static String description(MercadoPagoOrder order) {
        return describe(order.getPayment().getPurpose(), order.getConcept());
    }

    /** Lo que se cobra en el intento: la seña o el total del servicio, según el propósito del pago. */
    public static String describe(PaymentPurpose purpose, String concept) {
        return (purpose == PaymentPurpose.DEPOSIT ? "Seña – " : "Pago total – ") + concept;
    }

    private MercadoPagoOrdersClient.Buyer buyer(Booking booking) {
        var client = booking.getClient();
        var user = client.getUser();
        var registered = identities.firstCreatedAt(user.getId());
        return new MercadoPagoOrdersClient.Buyer(user.getEmailAccess(), client.getFirstName(), client.getLastName(),
                client.getIdentityDocument(),
                registered == null ? null : registered.atZone(agendaClock.getZone()).toOffsetDateTime());
    }

    public OnlinePaymentHistoryResponse history(UUID userId, UUID bookingId) {
        return Objects.requireNonNull(transactions.execute(status -> {
            var booking = bookings.lockOwnedById(bookingId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
            var history = orders.findAllByBookingIdOrderByAttemptNumberDesc(bookingId);
            boolean payable = booking.getRequestedPaymentAmount() != null && booking.getRequestedPaymentAmount().signum() > 0
                    && booking.getPaymentMethod() == PaymentMethod.MERCADO_PAGO
                    && booking.getStatus() == BookingStatus.PENDING_PAYMENT
                    && booking.getHeldUntil() != null && LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil());
            boolean approved = payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                    .anyMatch(p -> p.getStatus() == PaymentStatus.APPROVED
                        || p.getStatus() == PaymentStatus.APPROVED_BUT_BLOCKED
                        || p.getStatus() == PaymentStatus.REFUNDED || p.getStatus() == PaymentStatus.COMPENSATED);
            var active = history.stream().filter(o -> o.getAttemptStatus().isActive()).findFirst();
            boolean canContinue = payable && !approved && (active.isEmpty()
                    || active.get().getAttemptStatus() != OnlinePaymentAttemptStatus.PROCESSING);
            return new OnlinePaymentHistoryResponse(bookingId, booking.getRequestedPaymentAmount(),
                    history.isEmpty() ? currency : history.getFirst().getCurrency(),
                    booking.getHeldUntil(), canContinue, history.stream().map(o ->
                        new OnlinePaymentHistoryResponse.Attempt(o.getId(), o.getAttemptStatus(), o.getAmount(),
                            o.getCurrency(), o.getConcept(), o.getCreatedAt(), o.getStatusDetail())).toList());
        }));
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
