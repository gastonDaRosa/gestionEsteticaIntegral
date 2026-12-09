package com.gestionesteticaintegral.payments.dto;

import com.gestionesteticaintegral.payments.service.MercadoPagoWebhookService.Outcome;

public record PaymentReconciliationResponse(String orderId, Outcome outcome) { }
