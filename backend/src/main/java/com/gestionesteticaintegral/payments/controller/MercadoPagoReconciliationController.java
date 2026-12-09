package com.gestionesteticaintegral.payments.controller;

import com.gestionesteticaintegral.payments.service.MercadoPagoWebhookService;
import com.gestionesteticaintegral.payments.dto.PaymentReconciliationResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Permite a la administración repetir de forma segura la misma conciliación idempotente que utiliza el webhook. */
@RestController
@RequestMapping("/admin/mercado-pago/orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class MercadoPagoReconciliationController {
    private final MercadoPagoWebhookService webhooks;


    @PostMapping("/{orderId}/reconcile")
    public ResponseEntity<PaymentReconciliationResponse> reconcile(@PathVariable String orderId) {
        var outcome = webhooks.process(orderId);
        var body = new PaymentReconciliationResponse(orderId, outcome);
        return switch (outcome) {
            case RETRY_LATER -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
            case INVALID -> ResponseEntity.unprocessableEntity().body(body);
            case APPLIED, IGNORED -> ResponseEntity.ok(body);
        };
    }
}
