package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.bookings.service.BookingConfirmationService;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.LatePaymentIncident;
import com.gestionesteticaintegral.domain.Notification;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.LatePaymentIncidentRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;
import com.gestionesteticaintegral.repository.UserRepository;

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
    private final NotificationRepository notifications;
    private final UserRepository users;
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
        if ((payment.getStatus() == PaymentStatus.APPROVED && booking.getStatus() == BookingStatus.CONFIRMED)
                || payment.getStatus() == PaymentStatus.APPROVED_BUT_BLOCKED
                || payment.getStatus() == PaymentStatus.REJECTED)
            return Outcome.IGNORED;
        if ("created".equals(remote.status()) || "processing".equals(remote.status())
                || "action_required".equals(remote.status())) return Outcome.IGNORED;
        if ("processed".equals(remote.status()) && "accredited".equals(remote.statusDetail())) {
            if (remote.totalPaidAmount() == null
                    || remote.totalPaidAmount().compareTo(payment.getAmount()) < 0)
                return Outcome.INVALID;
            var now = LocalDateTime.now(agendaClock);
            if (booking.getStatus() == BookingStatus.PENDING_PAYMENT
                    && booking.getHeldUntil() != null && now.isBefore(booking.getHeldUntil())) {

                // CU45 -> CU46: pago acreditado con retención vigente (actor null = sistema)
                confirmations.confirm(booking.getId(), ConfirmationSource.APPROVED_ONLINE_PAYMENT, null);
                payment.approve(now, orderId);
                return Outcome.APPLIED;
            }
            if (booking.getStatus() == BookingStatus.PENDING_PAYMENT
                    && booking.getHeldUntil() != null && !now.isBefore(booking.getHeldUntil()))
                booking.expire(now);
            if (booking.getStatus() != BookingStatus.EXPIRED || booking.getHeldUntil() == null)
                return Outcome.RETRY_LATER;

            payment.approve(now, orderId);
            if (agenda.availableForLatePayment(booking.getProfessionalService().getId(),
                    booking.getStartsAt(), booking.getEndsAt())) {
                booking.confirmExpiredAfterAvailabilityCheck();
                return Outcome.APPLIED;
            }
            String reason = "Pago aprobado después del vencimiento; horario no disponible";
            payment.markApprovedButBlocked(reason);
            if (!incidents.existsByPaymentId(payment.getId())) {
                incidents.save(new LatePaymentIncident(payment, reason, now, booking.getHeldUntil()));
                queueAdminNotice(booking.getId());
            }
            return Outcome.APPLIED;
        }
        if ("failed".equals(remote.status()) || "canceled".equals(remote.status())) {
            if (payment.getStatus() == PaymentStatus.PENDING) {
                payment.reject("Mercado Pago informó " + remote.status());
                if (booking.getStatus() == BookingStatus.PENDING_PAYMENT)
                    booking.rejectOnlinePayment();
                return Outcome.APPLIED;
            }
            return Outcome.IGNORED;
        }
        return Outcome.IGNORED;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private void queueAdminNotice(UUID bookingId) {
        var booking = bookings.findById(bookingId).orElseThrow();
        for (var admin : users.findByRole(Role.ADMIN, Pageable.unpaged()).getContent()) {
            if (admin.getPhone() != null && !admin.getPhone().isBlank())
                notifications.save(Notification.forUser(admin, "LATE_APPROVED_PAYMENT",
                        admin.getPhone(), booking, java.time.Instant.now(agendaClock)));
        }
    }
}
