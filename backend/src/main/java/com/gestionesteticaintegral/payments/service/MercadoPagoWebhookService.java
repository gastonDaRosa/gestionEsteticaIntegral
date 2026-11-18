package com.gestionesteticaintegral.payments.service;

import java.time.*;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.notifications.service.OnlinePaymentNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Un evento firmado inicia una consulta autenticada; la evidencia del pago se guarda mediante commit antes de ejecutar CU46. */
@Service @RequiredArgsConstructor @Slf4j
public class MercadoPagoWebhookService {
    public enum Outcome { APPLIED, IGNORED, INVALID, RETRY_LATER }
    private record Processing(Outcome outcome, UUID orderId) { }
    private final MercadoPagoOrdersClient client;
    private final MercadoPagoOrderRepository orders;
    private final BookingRepository bookings;
    private final OnlinePaymentContinuationRepository continuations;
    private final OnlinePaymentNoticeRepository notices;
    private final OnlinePaymentVerificationRepository verifications;
    private final OnlinePaymentEvidenceService evidence;
    private final OnlinePaymentContinuationService continuationWorker;
    private final OnlinePaymentNotificationService notificationWorker;
    private final PlatformTransactionManager transactionManager;
    private final Clock agendaClock;
    @Value("${app.integrations.mercado-pago.application-id:}") private String expectedApplicationId;
    @Value("${app.integrations.mercado-pago.seller-user-id:}") private String expectedSellerUserId;

    public void recordRejectedCommunication(String orderId, String reason) {
        evidence.failure(orderId, "INVALID_COMMUNICATION", reason);
    }
    public Outcome process(String orderId) {
        if (blank(expectedApplicationId) || blank(expectedSellerUserId)) {
            evidence.failure(orderId, "CONFIGURATION_UNAVAILABLE", "Falta la identidad esperada de la integracion.");
            return Outcome.RETRY_LATER;
        }
        final MercadoPagoOrdersClient.OrderSnapshot remote;
        try { remote = client.get(orderId); }
        catch (MercadoPagoCommunicationException exception) {
            evidence.failure(orderId, "VERIFICATION_UNAVAILABLE", "No se pudo consultar el resultado con el proveedor.");
            return Outcome.RETRY_LATER;
        }
        final Processing result;
        try {
            var tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            result = Objects.requireNonNull(tx.execute(status -> apply(orderId, remote)));
        } catch (RuntimeException exception) {
            log.warn("No se pudo persistir el resultado CU45. No se ejecutara la continuacion.", exception);
            evidence.failure(orderId, "PERSISTENCE_ERROR", "No se pudo guardar el resultado. Se requiere reprocesamiento seguro.");
            return Outcome.RETRY_LATER;
        }
        // Cada worker utiliza transacciones independientes. Si falla, conserva las tareas pendientes en la base de datos.
        if (result.orderId() != null && result.outcome() != Outcome.INVALID) {
            try { continuationWorker.processForOrder(result.orderId()); }
            catch (RuntimeException exception) { log.warn("La continuacion CU45 se recuperara desde su tarea persistente", exception); }
            try { notificationWorker.processForOrder(result.orderId()); }
            catch (RuntimeException exception) { log.warn("Los avisos CU45 se recuperaran desde su cola persistente", exception); }
        }
        return result.outcome();
    }

    private Processing apply(String orderId, MercadoPagoOrdersClient.OrderSnapshot remote) {
        var known = orders.findByExternalOrderId(orderId);
        if (known.isEmpty()) return record(null, orderId, remote, "UNKNOWN_ORDER", true,
                "No se encontro el intento local. Revisar la vinculacion o reintentar su registro.", Outcome.RETRY_LATER);
        var booking = bookings.lockById(known.get().getBooking().getId()).orElseThrow();
        var local = orders.lockByExternalOrderId(orderId).orElseThrow();
        var payment = local.getPayment();
        if (remote == null || !orderId.equals(remote.id())
                || !local.getExternalReference().equals(remote.externalReference())
                || !local.getCurrency().equals(remote.currency()) || remote.totalAmount() == null
                || remote.totalAmount().compareTo(local.getAmount()) != 0
                || !expectedApplicationId.equals(remote.applicationId())
                || !expectedSellerUserId.equals(remote.sellerUserId()))
            return record(local, orderId, remote, "DISCREPANCY", true,
                    "No coinciden identificadores, vinculacion, importe, moneda o identidad del proveedor.", Outcome.INVALID);
        boolean approved = "processed".equals(remote.status()) && "accredited".equals(remote.statusDetail());
        if (approved && (remote.totalPaidAmount() == null || remote.totalPaidAmount().compareTo(local.getAmount()) != 0))
            return record(local, orderId, remote, "DISCREPANCY", true, "El importe acreditado no coincide con el acordado.", Outcome.INVALID);
        if (payment.getStatus() == PaymentStatus.APPROVED || payment.getStatus() == PaymentStatus.APPROVED_BUT_BLOCKED
                || payment.getStatus() == PaymentStatus.REFUNDED || payment.getStatus() == PaymentStatus.COMPENSATED)
            return record(local, orderId, remote, "DUPLICATE", false, "El resultado financiero ya fue registrado. No se vuelve a acreditar.", Outcome.IGNORED);
        if (payment.getStatus() == PaymentStatus.REJECTED) {
            return record(local, orderId, remote, approved ? "TERMINAL_STATE_CONFLICT" : "DUPLICATE", approved,
                    approved ? "El proveedor informa aprobacion para un intento previamente rechazado. Requiere revision."
                        : "El intento ya tiene un resultado definitivo.", approved ? Outcome.INVALID : Outcome.IGNORED);
        }
        if (approved) {
            if (orders.findAllByBookingIdOrderByAttemptNumberDesc(booking.getId()).stream()
                    .anyMatch(o -> !o.getId().equals(local.getId()) && o.getAttemptStatus() == OnlinePaymentAttemptStatus.APPROVED))
                return record(local, orderId, remote, "DUPLICATE_OBLIGATION", true,
                        "Otra transaccion ya acredito esta obligacion. Requiere revision del cobro adicional.", Outcome.INVALID);
            var now = LocalDateTime.now(agendaClock);
            payment.approve(now, orderId);
            local.recordStatus(OnlinePaymentAttemptStatus.APPROVED, "Pago acreditado y verificado.");
            if (continuations.findByOrderId(local.getId()).isEmpty())
                continuations.save(new OnlinePaymentContinuation(local, now));
            enqueueNotice(local, "ONLINE_PAYMENT_APPROVED");
            return record(local, orderId, remote, "APPROVED", false, "Aprobacion guardada; continuacion de reserva registrada.", Outcome.APPLIED);
        }
        if ("failed".equals(remote.status()) || "canceled".equals(remote.status())) {
            payment.reject("Mercado Pago informo " + remote.status());
            local.recordStatus("canceled".equals(remote.status()) ? OnlinePaymentAttemptStatus.CANCELLED : OnlinePaymentAttemptStatus.REJECTED,
                    "Resultado definitivo verificado con Mercado Pago.");
            if (booking.getStatus() == BookingStatus.PENDING_PAYMENT && booking.getHeldUntil() != null
                    && !LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil())) booking.expire(LocalDateTime.now(agendaClock));
            enqueueNotice(local, "canceled".equals(remote.status()) ? "ONLINE_PAYMENT_CANCELLED" : "ONLINE_PAYMENT_REJECTED");
            return record(local, orderId, remote, "REJECTED", false, "Resultado registrado sin confirmar la reserva.", Outcome.APPLIED);
        }
        if ("created".equals(remote.status()) || "processing".equals(remote.status()) || "action_required".equals(remote.status())) {
            if (!"created".equals(remote.status())) local.recordStatus(OnlinePaymentAttemptStatus.PROCESSING, "El pago sigue en procesamiento.");
            return record(local, orderId, remote, "PENDING", false, "Resultado pendiente; no se confirma la reserva.", Outcome.IGNORED);
        }
        return record(local, orderId, remote, "UNSUPPORTED_STATUS", true, "Estado remoto no reconocido. Requiere revision.", Outcome.IGNORED);
    }
    private void enqueueNotice(MercadoPagoOrder order, String type) {
        if (!notices.existsByOrderIdAndEventType(order.getId(), type))
            notices.save(new OnlinePaymentNotice(order, type, LocalDateTime.now(agendaClock)));
    }
    private Processing record(MercadoPagoOrder order, String id, MercadoPagoOrdersClient.OrderSnapshot remote,
            String result, boolean review, String detail, Outcome outcome) {
        verifications.save(new OnlinePaymentVerification(order, id, result, remote == null ? null : remote.status(),
                remote == null ? null : remote.statusDetail(), remote == null ? null : remote.totalAmount(),
                remote == null ? null : remote.currency(), detail, review, LocalDateTime.now(agendaClock)));
        return new Processing(outcome, order == null ? null : order.getId());
    }
    private static boolean blank(String text) { return text == null || text.isBlank(); }
}
