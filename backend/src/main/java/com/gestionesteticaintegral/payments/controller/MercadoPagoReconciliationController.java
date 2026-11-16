package com.gestionesteticaintegral.payments.controller;

import com.gestionesteticaintegral.payments.service.MercadoPagoWebhookService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

/** Allows an administrator to safely re-run the same idempotent reconciliation as a webhook. */
@RestController
@RequestMapping("/admin/mercado-pago/orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class MercadoPagoReconciliationController {
    private final MercadoPagoWebhookService webhooks;

    public record Result(String orderId, MercadoPagoWebhookService.Outcome outcome) { }

    @PostMapping("/{orderId}/reconcile")
    public ResponseEntity<Result> reconcile(@PathVariable String orderId) {
        var outcome = webhooks.process(orderId);
        var body = new Result(orderId, outcome);
        return switch (outcome) {
            case RETRY_LATER -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
            case INVALID -> ResponseEntity.unprocessableEntity().body(body);
            case APPLIED, IGNORED -> ResponseEntity.ok(body);
        };
    }
}
