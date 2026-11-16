package com.gestionesteticaintegral.payments.dto;

import java.math.BigDecimal;
import java.util.UUID;
import com.gestionesteticaintegral.domain.*;

public record PaymentConditionsResponse(UUID serviceId, String serviceName, BigDecimal price,
        PaymentMode paymentMode, DepositType depositType, BigDecimal depositValue,
        BigDecimal requiredAmount, boolean transferEnabled, boolean cashEnabled,
        boolean mercadoPagoEnabled, boolean mercadoPagoAvailable,
        boolean transferAvailable, int paymentHoldHours, int approvalHoldHours, long version, ServiceStatus serviceStatus,
        long settingsVersion, java.util.List<BankTransferSettingsDetails> accounts) {
    public static PaymentConditionsResponse from(TreatmentService service, PaymentSettings settings,
            java.util.List<BankTransferSettings> accounts, boolean mercadoPagoAvailable) {
        var terms = service.getPaymentConditions();
        return new PaymentConditionsResponse(service.getId(), service.getName(), service.getCurrentPrice(),
                terms.getMode(), terms.getDepositType(), terms.getDepositValue(), terms.requiredAmount(service.getCurrentPrice()),
                settings.isTransferEnabled(), settings.isCashEnabled() && service.getCurrentDeposit().signum() == 0
                        && service.getCurrentPrice().signum() > 0,
                settings.isMercadoPagoEnabled(), mercadoPagoAvailable, !accounts.isEmpty(),
                settings.getPaymentHoldHours(), settings.getApprovalHoldHours(), service.getVersion(), service.getStatus(),
                settings.getVersion(), accounts.stream().map(BankTransferSettingsDetails::from).toList());
    }
}
