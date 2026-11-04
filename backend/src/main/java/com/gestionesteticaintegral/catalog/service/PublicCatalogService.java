package com.gestionesteticaintegral.catalog.service;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.catalog.agenda.AgendaService;
import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.shared.exception.*;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicCatalogService {
    private final TreatmentServiceRepository services;
    private final ProfessionalServiceRepository offerings;
    private final AgendaService agenda;
    private final Clock agendaClock;

    public record Slot(UUID professionalServiceId, String professionalName,
            LocalDateTime startsAt, LocalDateTime endsAt) { }

    public List<ServiceResponse> list() {
        return services.findByStatusOrderByNameAscIdAsc(ServiceStatus.PUBLISHED)
                .stream().map(ServiceResponse::from).toList();
    }

    public ServiceResponse detail(UUID id) { return ServiceResponse.from(published(id)); }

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
