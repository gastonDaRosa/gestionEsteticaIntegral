package com.gestionesteticaintegral.catalog.dto;

import java.math.BigDecimal;
import java.util.UUID;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.ServiceStatus;

// Expone los datos del catálogo sin serializar entidades ni relaciones JPA.
public record ServiceResponse(UUID id, String name, int durationMinutes,
        BigDecimal currentPrice, BigDecimal currentDeposit, ServiceStatus status,
        String description, String conditions, int waitingMinutes, boolean paymentConditionsConfigured,
        com.gestionesteticaintegral.domain.PaymentMode paymentMode,
        com.gestionesteticaintegral.domain.DepositType depositType, BigDecimal depositValue,
        boolean specialDay) {
    public static ServiceResponse from(TreatmentService service) {
        return new ServiceResponse(service.getId(), service.getName(), service.getDurationMinutes(),
                service.getCurrentPrice(), service.getCurrentDeposit(), service.getStatus(),
                service.getDescription(), service.getConditions(), service.getWaitingMinutes(), service.isPaymentConditionsConfigured(),
                service.getPaymentConditions().getMode(), service.getPaymentConditions().getDepositType(),
                service.getPaymentConditions().getDepositValue(), service.isSpecialDay());
    }
}
