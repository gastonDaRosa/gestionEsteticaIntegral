package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Ejecuta, después del commit, las cancelaciones pedidas por {@link MercadoPagoCancellationRequests}.
 *
 * <p>Cada orden se reserva en una transacción propia, se llama a Mercado Pago fuera de la transacción con la
 * misma clave idempotente en todos los reintentos y, cualquiera sea la respuesta, el estado real se toma con la
 * consulta GET del webhook ({@link MercadoPagoWebhookService#process}). Así, si el pago se acreditó mientras se
 * pedía la cancelación, se aplica el mismo tratamiento de pago tardío que ya existe: la cancelación no cambia la
 * resolución económica de un pago acreditado.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MercadoPagoOrderCancellationService {
    private final MercadoPagoOrderRepository orders;
    private final MercadoPagoOrdersClient client;
    private final MercadoPagoWebhookService webhooks;
    private final PlatformTransactionManager transactionManager;
    private final Clock agendaClock;

    private record Claim(String externalOrderId, UUID idempotencyKey) { }

    public void processDue() {
        orders.dueCancellations(LocalDateTime.now(agendaClock), PageRequest.of(0, 20)).forEach(this::process);
    }

    public void process(UUID localOrderId) {
        var claim = tx().execute(status -> {
            var order = orders.lockById(localOrderId).orElse(null);
            var now = LocalDateTime.now(agendaClock);
            if (order == null || !order.cancellationDue(now)) return null;
            order.claimCancellation(now);
            return new Claim(order.getExternalOrderId(), order.getCancelIdempotencyKey());
        });
        if (claim == null) return;
        final MercadoPagoOrdersClient.CancelResult result;
        try {
            result = client.cancel(claim.externalOrderId(), claim.idempotencyKey());
        } catch (MercadoPagoCommunicationException | BusinessRuleException exception) {
            log.warn("No se pudo cancelar la orden {} de Mercado Pago; se reintentará", claim.externalOrderId());
            record(localOrderId, null, "No se pudo cancelar la orden en Mercado Pago. Se reintentará.");
            return;
        }
        if (result == null) {
            record(localOrderId, null, "Mercado Pago no informó el resultado de la cancelación. Se reintentará.");
            return;
        }
        record(localOrderId, result == MercadoPagoOrdersClient.CancelResult.CANCELLED ? "CANCELLED" : "NOT_CANCELLED", null);
        // El estado remoto manda: cancelada, pagada o en proceso. Si la consulta falla, el webhook la repite.
        try { webhooks.process(claim.externalOrderId()); }
        catch (RuntimeException exception) { log.warn("La orden {} se verificará con el próximo webhook", claim.externalOrderId()); }
    }

    private void record(UUID localOrderId, String result, String error) {
        tx().executeWithoutResult(status -> orders.lockById(localOrderId).ifPresent(order -> {
            var now = LocalDateTime.now(agendaClock);
            if (result != null) order.finishCancellation(result, now);
            else order.failCancellation(error, now);
        }));
    }

    private TransactionTemplate tx() {
        var tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tx;
    }
}
