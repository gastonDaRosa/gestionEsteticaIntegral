package com.gestionesteticaintegral.payment;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;

import lombok.RequiredArgsConstructor;

/** The signed callback is only a trigger; the authenticated GET Order is authoritative. */
@Service
@RequiredArgsConstructor
public class MercadoPagoWebhookService {
    public enum Outcome { APPLIED, IGNORED, RETRY_LATER }

    private final MercadoPagoOrdersClient client;
    private final MercadoPagoOrderRepository orders;
    private final BookingRepository bookings;
    private final TransactionTemplate transactions;
    private final Clock agendaClock;

    public Outcome process(String orderId) {
        var remote = client.get(orderId);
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
                || !booking.getId().toString().equals(remote.externalReference())
                || !"UYU".equals(remote.currency())
                || remote.totalAmount() == null
                || remote.totalAmount().compareTo(payment.getAmount()) != 0) {
            throw new IllegalStateException("Mercado Pago order does not match the local booking payment");
        }
        if (payment.getStatus() == PaymentStatus.APPROVED && booking.getStatus() == BookingStatus.CONFIRMED)
            return Outcome.IGNORED;
        if ("created".equals(remote.status()) || "processing".equals(remote.status())
                || "action_required".equals(remote.status())) return Outcome.IGNORED;
        if ("processed".equals(remote.status()) && "accredited".equals(remote.statusDetail())) {
            if (remote.totalPaidAmount() == null
                    || remote.totalPaidAmount().compareTo(payment.getAmount()) < 0)
                throw new IllegalStateException("Mercado Pago order is not fully paid");
            var now = LocalDateTime.now(agendaClock);
            if (booking.getStatus() != BookingStatus.PENDING_PAYMENT
                    || booking.getHeldUntil() == null || !now.isBefore(booking.getHeldUntil()))
                return Outcome.RETRY_LATER; // Resolved by the late-payment increment.
            payment.approve(now, orderId);
            booking.confirm();
            return Outcome.APPLIED;
        }
        if ("failed".equals(remote.status()) || "canceled".equals(remote.status()))
            return Outcome.RETRY_LATER; // Rejection and slot release are handled next.
        return Outcome.IGNORED;
    }
}
