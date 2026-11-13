package com.gestionesteticaintegral.catalog.service;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.catalog.dto.ServiceRequest;
import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceManagementService {
    private final TreatmentServiceRepository repository;
    private final com.gestionesteticaintegral.payments.service.PaymentConditionsAuditService paymentAudit;

    public List<ServiceResponse> list() {
        return repository.findAll(Sort.by("name").ascending().and(Sort.by("id")))
                .stream().map(ServiceResponse::from).toList();
    }

    public ServiceResponse get(UUID id) {
        return ServiceResponse.from(find(id));
    }

    @Transactional
    public ServiceResponse create(ServiceRequest request) {
        var service = new TreatmentService(request.name(), request.durationMinutes(),
                request.currentPrice(), request.currentDeposit());
        service.updatePublicDetails(request.description(), request.conditions(), request.waitingMinutes());
        repository.saveAndFlush(service);
        paymentAudit.record(service);
        return ServiceResponse.from(service);
    }

    @Transactional
    public ServiceResponse update(UUID id, ServiceRequest request) {
        var service = find(id);
        // Actualiza solo el catálogo: no recalcula importes ni horarios de reservas.
        try {
            service.updateDetails(request.name(), request.durationMinutes(),
                    request.currentPrice(), request.currentDeposit());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException("INVALID_PAYMENT_CONDITIONS", exception.getMessage());
        }
        service.updatePublicDetails(request.description(), request.conditions(), request.waitingMinutes());
        repository.flush();
        paymentAudit.record(service);
        return ServiceResponse.from(service);
    }

    @Transactional
    public ServiceResponse publish(UUID id) {
        var service = find(id);
        try {
            service.publish();
        } catch (IllegalStateException exception) {
            throw new ConflictException("SERVICE_ALREADY_PUBLISHED", exception.getMessage());
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BusinessRuleException("SERVICE_NOT_READY", "Completá y corregí los datos del servicio antes de publicarlo");
        }
        repository.flush();
        return ServiceResponse.from(service);
    }

    @Transactional
    public ServiceResponse deactivate(UUID id) {
        var service = find(id);
        try {
            service.deactivate();
        } catch (IllegalStateException exception) {
            throw new ConflictException("SERVICE_ALREADY_INACTIVE", exception.getMessage());
        }
        repository.flush();
        return ServiceResponse.from(service);
    }

    private TreatmentService find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El servicio no existe"));
    }
}
