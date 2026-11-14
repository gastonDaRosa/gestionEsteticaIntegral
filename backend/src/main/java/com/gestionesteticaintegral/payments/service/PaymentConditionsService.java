package com.gestionesteticaintegral.payments.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.payment.MercadoPagoOrdersClient;
import com.gestionesteticaintegral.payments.dto.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.shared.exception.*;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentConditionsService {
    private final TreatmentServiceRepository services;
    private final BankTransferSettingsService bankSettings;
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
        if (request.transferEnabled() && !bankSettings.current().configured())
            throw new BusinessRuleException("BANK_TRANSFER_UNAVAILABLE", "Configurá los datos bancarios antes de habilitar transferencias");
        if (request.mercadoPagoEnabled() && !mercadoPago.isConfigured())
            throw new BusinessRuleException("MERCADO_PAGO_NOT_CONFIGURED",
                    "Mercado Pago no está configurado para recibir pagos");
        try {
            var terms = new PaymentConditions(request.paymentMode(), request.depositType(),
                    request.depositValue(), request.transferEnabled(), request.cashEnabled(),
                    request.mercadoPagoEnabled(), service.getCurrentPrice());
            if (request.cashEnabled() && (terms.requiredAmount(service.getCurrentPrice()).signum() > 0
                    || service.getCurrentPrice().signum() == 0))
                throw new IllegalArgumentException("El efectivo al asistir solo se admite en servicios con precio positivo que aceptan reserva sin seña");
            if (terms.requiredAmount(service.getCurrentPrice()).signum() > 0
                    && !request.transferEnabled() && !request.mercadoPagoEnabled())
                throw new IllegalArgumentException("Habilitá transferencia o Mercado Pago para recibir el pago");
            service.configurePaymentConditions(terms);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BusinessRuleException("INVALID_PAYMENT_CONDITIONS", exception.getMessage());
        }
        services.flush();
        audit.record(service);
        return response(service);
    }

    private PaymentConditionsResponse response(TreatmentService service) {
        return PaymentConditionsResponse.from(service, bankSettings.current().configured(), mercadoPago.isConfigured());
    }
    private TreatmentService find(UUID id) {
        return services.findById(id).orElseThrow(() -> new ResourceNotFoundException("El servicio no existe"));
    }
}
