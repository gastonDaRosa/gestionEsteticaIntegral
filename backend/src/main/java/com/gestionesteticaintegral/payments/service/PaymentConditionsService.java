package com.gestionesteticaintegral.payments.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.payments.service.MercadoPagoOrdersClient;
import com.gestionesteticaintegral.payments.dto.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.shared.exception.*;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentConditionsService {
    private final TreatmentServiceRepository services;
    private final PaymentSettingsService paymentSettings;
    private final MercadoPagoOrdersClient mercadoPago;
    private final PaymentConditionsRevisionRepository revisions;
    private final PaymentConditionsAuditService audit;
    private final UserRepository users;

    public PaymentConditionsResponse get(UUID serviceId) {
        return response(find(serviceId));
    }

    public List<PaymentConditionsRevisionResponse> history(UUID serviceId) {
        find(serviceId);
        return revisions.findByServiceIdOrderByChangedAtDescIdDesc(serviceId).stream()
                .map(item -> PaymentConditionsRevisionResponse.from(item, item.getChangedBy() == null
                        ? "Configuración inicial" : users.findById(item.getChangedBy()).map(user ->
                                user.getDisplayName() == null || user.getDisplayName().isBlank()
                                        ? user.getEmailAccess() : user.getDisplayName()).orElse("Administración"))).toList();
    }

    @Transactional
    public PaymentConditionsResponse update(UUID serviceId, PaymentConditionsRequest request) {
        var service = find(serviceId);
        if (service.getVersion() != request.version())
            throw new ConflictException("PAYMENT_CONDITIONS_CHANGED", "La configuración cambió. Recargá los datos antes de guardar");
        if (service.getStatus() == ServiceStatus.INACTIVE)
            throw new BusinessRuleException("SERVICE_INACTIVE", "El servicio está inactivo. Seleccioná otro servicio");
        try {
            var terms = new PaymentConditions(request.paymentMode(), request.depositType(),
                    request.depositValue(), true, false, false, service.getCurrentPrice());
            service.configurePaymentConditions(terms);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BusinessRuleException("INVALID_PAYMENT_CONDITIONS", exception.getMessage());
        }
        services.flush();
        audit.record(service);
        return response(service);
    }

    private PaymentConditionsResponse response(TreatmentService service) {
        return PaymentConditionsResponse.from(service, paymentSettings.current(), paymentSettings.accounts(), mercadoPago.isConfigured());
    }
    private TreatmentService find(UUID id) {
        return services.findById(id).orElseThrow(() -> new ResourceNotFoundException("El servicio no existe"));
    }
}
