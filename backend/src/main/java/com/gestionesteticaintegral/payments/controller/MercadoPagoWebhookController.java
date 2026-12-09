package com.gestionesteticaintegral.payments.controller;

import com.gestionesteticaintegral.payments.service.MercadoPagoWebhookService;
import com.gestionesteticaintegral.payments.service.MercadoPagoWebhookSignature;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/webhooks/mercado-pago")
@RequiredArgsConstructor
public class MercadoPagoWebhookController {
    private final MercadoPagoWebhookSignature signatures;
    private final MercadoPagoWebhookService webhooks;

    @PostMapping("/orders")
    public ResponseEntity<Void> receive(
            @RequestHeader(value = "x-signature", required = false) String signature,
            @RequestHeader(value = "x-request-id", required = false) String requestId,
            @RequestParam(value = "data.id", required = false) String dataId,
            @RequestParam(value = "type", required = false) String type,
            @RequestBody JsonNode body) {
        if (!signatures.isConfigured()) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        if (!signatures.valid(signature, requestId, dataId)) {
            webhooks.recordRejectedCommunication(dataId, "Firma ausente, invalida o fuera de tolerancia.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (body == null || dataId == null || !"order".equals(type)
                || !"order".equals(body.path("type").asText())
                || !dataId.equals(body.path("data").path("id").asText())) {
            webhooks.recordRejectedCommunication(dataId, "El tipo de evento o su identificador no coinciden.");
            return ResponseEntity.unprocessableEntity().build();
        }
        var outcome = webhooks.process(dataId);
        return switch (outcome) {
            case RETRY_LATER -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
            case INVALID -> ResponseEntity.unprocessableEntity().build();
            case APPLIED, IGNORED -> ResponseEntity.ok().build();
        };
    }
}
