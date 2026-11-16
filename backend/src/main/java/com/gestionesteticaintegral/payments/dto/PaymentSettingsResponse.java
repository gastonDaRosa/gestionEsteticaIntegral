package com.gestionesteticaintegral.payments.dto;

import java.util.List;

public record PaymentSettingsResponse(boolean transferEnabled, boolean cashEnabled, boolean mercadoPagoEnabled,
        boolean mercadoPagoAvailable, int paymentHoldHours, int approvalHoldHours, long version,
        List<BankTransferSettingsDetails> accounts) { }
