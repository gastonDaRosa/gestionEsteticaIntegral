package com.gestionesteticaintegral.payments.service;

import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import com.gestionesteticaintegral.notifications.service.OnlinePaymentNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component @RequiredArgsConstructor @Slf4j
@ConditionalOnProperty(name = "app.payments.processing.enabled", havingValue = "true", matchIfMissing = true)
public class OnlinePaymentRecoveryScheduler {
    private final OnlinePaymentContinuationService continuations;
    private final OnlinePaymentNotificationService notifications;
    private final MercadoPagoOrderCancellationService cancellations;
    @Scheduled(fixedDelayString = "${app.payments.processing.interval-ms:5000}", initialDelayString = "${app.payments.processing.initial-delay-ms:10000}")
    public void recover() {
        try { continuations.processDue(); } catch (RuntimeException exception) { log.warn("No se pudo recuperar continuaciones CU45", exception); }
        try { notifications.processDue(); } catch (RuntimeException exception) { log.warn("No se pudo recuperar avisos CU45", exception); }
        try { cancellations.processDue(); } catch (RuntimeException exception) { log.warn("No se pudo cancelar órdenes impagas de Mercado Pago", exception); }
    }
}
