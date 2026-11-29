package com.gestionesteticaintegral.catalog.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.domain.ServiceStatus;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/** Public CU01 selection. CU02 rechecks the selected slot when creating a booking. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicCatalogService {
    private final TreatmentServiceRepository services;
    private final ProfessionalServiceRepository offerings;
    private final AgendaService agenda;
    private final Clock agendaClock;
    private final ServiceImageService images;

    public record Slot(UUID professionalServiceId, String professionalName,
            LocalDateTime startsAt, LocalDateTime endsAt) { }
    public record ProfessionalOption(UUID professionalServiceId, String name) { }

    public List<ServiceResponse> list() {
        var published = services.findByStatusOrderByNameAscIdAsc(ServiceStatus.PUBLISHED);
        var photos = images.forServices(published.stream().map(TreatmentService::getId).toList());
        return published.stream().map(service -> ServiceResponse.from(service,
                photos.getOrDefault(service.getId(), List.of()))).toList();
    }

    public ServiceResponse detail(UUID id) {
        var service = published(id);
        return ServiceResponse.from(service, images.list(service.getId()));
    }

    public List<ProfessionalOption> professionals(UUID serviceId) {
        var treatment = published(serviceId);
        return offerings.findByTreatmentServiceAndEnabledTrue(treatment).stream()
                .filter(offering -> offering.getProfessional().getUser().getStatus() == UserStatus.ACTIVE
                        && offering.getProfessional().getUser().getRole().canBeProfessional())
                .map(offering -> new ProfessionalOption(offering.getId(),
                        offering.getProfessional().getName()))
                .sorted(Comparator.comparing(ProfessionalOption::name)
                        .thenComparing(ProfessionalOption::professionalServiceId)).toList();
    }

    public List<Slot> availability(UUID id, LocalDate date) {
        var treatment = published(id);
        var today = LocalDate.now(agendaClock);
        if (date.isBefore(today) || date.isAfter(today.plusDays(365)))
            throw new BusinessRuleException("INVALID_PERIOD", "Consultá una fecha entre hoy y los próximos 365 días");
        var result = new ArrayList<Slot>();
        for (var offering : offerings.findByTreatmentServiceAndEnabledTrue(treatment)) {
            for (var start : agenda.availableStarts(offering, date)) {
                result.add(new Slot(offering.getId(), offering.getProfessional().getName(),
                        start, start.plusMinutes(treatment.getDurationMinutes())));
            }
        }
        return result.stream().sorted(Comparator.comparing(Slot::startsAt)
                .thenComparing(Slot::professionalName).thenComparing(Slot::professionalServiceId)).toList();
    }

    private TreatmentService published(UUID id) {
        return services.findById(id).filter(TreatmentService::isPublished)
                .orElseThrow(() -> new ResourceNotFoundException("El servicio ya no se encuentra disponible"));
    }
}
