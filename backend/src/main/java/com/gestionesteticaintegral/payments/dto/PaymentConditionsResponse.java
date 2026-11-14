package com.gestionesteticaintegral.payments.dto;

import java.math.BigDecimal;
import java.util.UUID;
import com.gestionesteticaintegral.domain.*;

public record PaymentConditionsResponse(UUID serviceId, String serviceName, BigDecimal price,
        PaymentMode paymentMode, DepositType depositType, BigDecimal depositValue,
        BigDecimal requiredAmount, boolean transferEnabled, boolean cashEnabled,
        boolean mercadoPagoEnabled, boolean mercadoPagoAvailable,
        boolean transferAvailable, int paymentHoldHours, int approvalHoldHours, long version, ServiceStatus serviceStatus) {
    public static PaymentConditionsResponse from(TreatmentService service, boolean transferAvailable,
            boolean mercadoPagoAvailable) {
        var terms = service.getPaymentConditions();
        return new PaymentConditionsResponse(service.getId(), service.getName(), service.getCurrentPrice(),
                terms.getMode(), terms.getDepositType(), terms.getDepositValue(),
                terms.requiredAmount(service.getCurrentPrice()), terms.isTransferEnabled(),
                terms.isCashEnabled() && terms.requiredAmount(service.getCurrentPrice()).signum() == 0 && service.getCurrentPrice().signum() > 0,
                terms.isMercadoPagoEnabled(), mercadoPagoAvailable,
                transferAvailable, 12, 24, service.getVersion(), service.getStatus());
    }
}
