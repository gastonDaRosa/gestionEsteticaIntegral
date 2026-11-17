package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import com.gestionesteticaintegral.payments.event.LateOnlinePaymentEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.bookings.service.BookingConfirmationService;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.LatePaymentIncident;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.LatePaymentIncidentRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;

import lombok.RequiredArgsConstructor;

/** The signed callback is only a trigger; the authenticated GET Order is authoritative. */
@Service
@RequiredArgsConstructor
public class MercadoPagoWebhookService {
    public enum Outcome { APPLIED, IGNORED, INVALID, RETRY_LATER }

    private final MercadoPagoOrdersClient client;
    private final MercadoPagoOrderRepository orders;
    private final BookingRepository bookings;
    private final AgendaService agenda;
    private final LatePaymentIncidentRepository incidents;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactions;
    private final Clock agendaClock;
    private final BookingConfirmationService confirmations;

    @Value("${app.integrations.mercado-pago.application-id:}")
    private String expectedApplicationId;

    @Value("${app.integrations.mercado-pago.seller-user-id:}")
    private String expectedSellerUserId;

    public Outcome process(String orderId) {
        if (blank(expectedApplicationId) || blank(expectedSellerUserId)) return Outcome.RETRY_LATER;
        final MercadoPagoOrdersClient.OrderSnapshot remote;
        try {
            remote = client.get(orderId);
        } catch (MercadoPagoCommunicationException exception) {
            return Outcome.RETRY_LATER;
        }
        return Objects.requireNonNull(transactions.execute(status -> apply(orderId, remote)));
    }

    private Outcome apply(String orderId, MercadoPagoOrdersClient.OrderSnapshot remote) {
        var known = orders.findByExternalOrderId(orderId);
        if (known.isEmpty()) return Outcome.RETRY_LATER;
        var booking = bookings.lockById(known.get().getBooking().getId())
                .orElseThrow(() -> new IllegalStateException("Booking disappeared during payment processing"));
        var local = orders.lockByExternalOrderId(orderId)
                .orElseThrow(() -> new IllegalStateException("Order disappeared during payment processing"));
        var payment = local.getPayment();
        if (!orderId.equals(remote.id())
                || !local.getExternalReference().equals(remote.externalReference())
                || !local.getCurrency().equals(remote.currency())
                || remote.totalAmount() == null
                || remote.totalAmount().compareTo(local.getAmount()) != 0
                || !expectedApplicationId.equals(remote.applicationId())
                || !expectedSellerUserId.equals(remote.sellerUserId()))
            return Outcome.INVALID;
        if (payment.getStatus() == PaymentStatus.APPROVED_BUT_BLOCKED) {
            events.publishEvent(new LateOnlinePaymentEvent(booking.getId()));
            return Outcome.IGNORED;
        }
        if ((payment.getStatus() == PaymentStatus.APPROVED && booking.getStatus() == BookingStatus.CONFIRMED)
                || payment.getStatus() == PaymentStatus.REJECTED
                || payment.getStatus() == PaymentStatus.REFUNDED
                || payment.getStatus() == PaymentStatus.COMPENSATED)
            return Outcome.IGNORED;
        if ("created".equals(remote.status()) || "processing".equals(remote.status())
                || "action_required".equals(remote.status())) {
            if (!"created".equals(remote.status()))
                local.recordStatus(OnlinePaymentAttemptStatus.PROCESSING, "El proveedor est· procesando el intento.");
            return Outcome.IGNORED;
        }
        if ("processed".equals(remote.status()) && "accredited".equals(remote.statusDetail())) {
            if (remote.totalPaidAmount() == null
                    || remote.totalPaidAmount().compareTo(payment.getAmount()) < 0)
                return Outcome.INVALID;
            if (orders.findAllByBookingIdOrderByAttemptNumberDesc(booking.getId()).stream()
                    .anyMatch(o -> !o.getId().equals(local.getId())
                        && o.getAttemptStatus() == OnlinePaymentAttemptStatus.APPROVED)) return Outcome.INVALID;
            var now = LocalDateTime.now(agendaClock);
            if (booking.getStatus() == BookingStatus.PENDING_PAYMENT
                    && booking.getHeldUntil() != null && now.isBefore(booking.getHeldUntil())) {

                // CU45 -> CU46: pago acreditado con retenci√≥n vigente (actor null = sistema)
                confirmations.confirm(booking.getId(), ConfirmationSource.APPROVED_ONLINE_PAYMENT, null);
                payment.approve(now, orderId);
                local.recordStatus(OnlinePaymentAttemptStatus.APPROVED, "Pago acreditado y verificado.");
                return Outcome.APPLIED;
            }
            if (booking.getStatus() == BookingStatus.PENDING_PAYMENT
                    && booking.getHeldUntil() != null && !now.isBefore(booking.getHeldUntil()))
                booking.expire(now);
            if (booking.getStatus() != BookingStatus.EXPIRED || booking.getHeldUntil() == null)
                return Outcome.RETRY_LATER;

            payment.approve(now, orderId);
            local.recordStatus(OnlinePaymentAttemptStatus.APPROVED, "Pago acreditado y verificado.");
            if (agenda.availableForLatePayment(booking.getProfessionalService().getId(),
                    booking.getStartsAt(), booking.getEndsAt())) {
                confirmations.confirmExpiredOnlinePayment(booking.getId());
                return Outcome.APPLIED;
            }
            String reason = "Pago aprobado despu√©s del vencimiento; horario no disponible";
            payment.markApprovedButBlocked(reason);
            if (!incidents.existsByPaymentId(payment.getId())) {
                incidents.save(new LatePaymentIncident(payment, reason, now, booking.getHeldUntil()));
                events.publishEvent(new LateOnlinePaymentEvent(booking.getId()));
            }
            return Outcome.APPLIED;
        }
        if ("failed".equals(remote.status()) || "canceled".equals(remote.status())) {
            if (payment.getStatus() == PaymentStatus.PENDING) {
                payment.reject("Mercado Pago inform√≥ " + remote.status());
                local.recordStatus("canceled".equals(remote.status())
                        ? OnlinePaymentAttemptStatus.CANCELLED : OnlinePaymentAttemptStatus.REJECTED,
                        "Mercado Pago confirmÛ el resultado del intento.");
                // Keep the original hold: a definitive rejection can be retried before it expires.
                if (booking.getStatus() == BookingStatus.PENDING_PAYMENT && booking.getHeldUntil() != null
                        && !LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil()))
                    booking.expire(LocalDateTime.now(agendaClock));
                return Outcome.APPLIED;
            }
            return Outcome.IGNORED;
        }
        return Outcome.IGNORED;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

}
