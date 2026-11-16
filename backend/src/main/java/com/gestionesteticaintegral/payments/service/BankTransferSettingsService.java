package com.gestionesteticaintegral.payments.service;

import com.gestionesteticaintegral.payments.dto.BankTransferSettingsDetails;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.BankTransferSettings;
import com.gestionesteticaintegral.repository.BankTransferSettingsRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BankTransferSettingsService {
    private final BankTransferSettingsRepository settings;
    private final com.gestionesteticaintegral.repository.PaymentSettingsRepository paymentSettings;

    @Transactional(readOnly = true)
    public BankTransferSettingsDetails current() {
        return settings.findById("MAIN").map(BankTransferSettingsDetails::from)
                .orElse(new BankTransferSettingsDetails(false, "", "", "", "", "", ""));
    }

    public BankTransferSettings configuredEntity() {
        return settings.findById("MAIN").orElseThrow(() ->
                new BusinessRuleException("BANK_TRANSFER_UNAVAILABLE",
                        "La transferencia aÃºn no tiene datos bancarios configurados"));
    }

    @Transactional
    public BankTransferSettingsDetails update(BankTransferSettingsDetails input) {
        var policy = paymentSettings.lockCurrent().orElseThrow();
        var current = settings.findById("MAIN").orElseGet(BankTransferSettings::forMainLocation);
        try {
            current.update(input.bankName(), input.accountHolder(), input.accountType(),
                    input.accountNumber(), input.currency(), input.instructions());
            if (!"UYU".equalsIgnoreCase(current.getCurrency()))
                throw new IllegalArgumentException("La cuenta debe recibir pagos en UYU");
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException("INVALID_BANK_DETAILS", exception.getMessage());
        }
        policy.update(policy.isTransferEnabled(), policy.isCashEnabled(), policy.isMercadoPagoEnabled(),
                policy.getPaymentHoldHours(), policy.getApprovalHoldHours());
        return BankTransferSettingsDetails.from(settings.save(current));
    }
}
