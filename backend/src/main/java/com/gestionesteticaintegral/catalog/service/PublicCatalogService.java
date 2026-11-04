package com.gestionesteticaintegral.catalog.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.catalog.agenda.AgendaService;
import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.ServiceStatus;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.ProfessionalAvailabilityRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.RecurringServiceAvailabilityRepository;
import com.gestionesteticaintegral.repository.ServiceAvailabilityRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/** Public CU01 selection. Every displayed slot is checked again when CU02 creates the booking. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicCatalogService {
    private final TreatmentServiceRepository services;
    private final ProfessionalServiceRepository offerings;
    private final ProfessionalAvailabilityRepository professionalHours;
    private final ServiceAvailabilityRepository datedHours;
    private final RecurringServiceAvailabilityRepository recurringServiceHours;
    private final AgendaService agenda;
    private final Clock agendaClock;

    public record Slot(UUID professionalServiceId, String professionalName,
            LocalDateTime startsAt, LocalDateTime endsAt) { }
    public record ProfessionalOption(UUID professionalServiceId, String name) { }

    public List<ServiceResponse> services() {
        return services.findByStatusOrderByNameAscIdAsc(ServiceStatus.PUBLISHED).stream()
                .map(ServiceResponse::from).toList();
    }

    public ServiceResponse service(UUID serviceId) {
        return ServiceResponse.from(services.findById(serviceId)
                .filter(service -> service.isPublished())
                .orElseThrow(() -> new ResourceNotFoundException("Tratamiento no disponible")));
    }

    public List<ProfessionalOption> professionals(UUID serviceId) {
        var treatment = services.findById(serviceId)
                .filter(service -> service.isPublished())
                .orElseThrow(() -> new ResourceNotFoundException("Tratamiento no disponible"));
        return offerings.findByTreatmentServiceAndEnabledTrue(treatment).stream()
                .filter(offering -> offering.getProfessional().getUser().getStatus() == UserStatus.ACTIVE
                        && offering.getProfessional().getUser().getRole().canBeProfessional())
                .map(offering -> new ProfessionalOption(offering.getId(),
                        offering.getProfessional().getName()))
                .sorted(Comparator.comparing(ProfessionalOption::name)
                        .thenComparing(ProfessionalOption::professionalServiceId)).toList();
    }

    public List<Slot> availability(UUID serviceId, LocalDate date) {
        var treatment = services.findById(serviceId)
                .filter(service -> service.isPublished())
                .orElseThrow(() -> new ResourceNotFoundException("Tratamiento no disponible"));
        var agendaSnapshot = agenda.get();
        if (date.isBefore(LocalDate.now(agendaClock)) || agendaSnapshot.version() < 0) return List.of();

        var result = new ArrayList<Slot>();
        var centerHours = agendaSnapshot.definition().weeklySlots();
        for (var offering : offerings.findByTreatmentServiceAndEnabledTrue(treatment)) {
            var professional = offering.getProfessional();
            if (professional.getUser().getStatus() != UserStatus.ACTIVE
                    || !professional.getUser().getRole().canBeProfessional()) continue;

            var starts = new TreeSet<LocalDateTime>();
            int duration = treatment.getDurationMinutes();
            if (offering.getAvailabilityMode() != AvailabilityMode.SPECIFIC_WINDOWS) {
                centerHours.stream().filter(slot -> slot.weekday() == date.getDayOfWeek().getValue())
                        .forEach(slot -> addCandidates(starts, date.atTime(slot.startTime()),
                                date.atTime(slot.endTime()), duration));
            }
            if (offering.getAvailabilityMode() == AvailabilityMode.GENERAL) {
                professionalHours.findByProfessionalAndEnabledTrue(professional).stream()
                        .filter(slot -> slot.getWeekday() == date.getDayOfWeek()
                                && !date.isBefore(slot.getEffectiveFrom())
                                && (slot.getEffectiveUntil() == null || !date.isAfter(slot.getEffectiveUntil())))
                        .forEach(slot -> addCandidates(starts, date.atTime(slot.getStartTime()),
                                date.atTime(slot.getEndTime()), duration));
            } else if (offering.getAvailabilityMode() == AvailabilityMode.SPECIFIC_WINDOWS) {
                datedHours.publishedForOffering(offering, date.atStartOfDay(), date.plusDays(1).atStartOfDay())
                        .forEach(slot -> addCandidates(starts, slot.getStartsAt(), slot.getEndsAt(), duration));
                recurringServiceHours.publishedForOfferingOn(offering,
                        date.getDayOfWeek().getValue(), date).stream()
                        .filter(rule -> rule.occursOn(date))
                        .forEach(rule -> addCandidates(starts, date.atTime(rule.getStartTime()),
                                date.atTime(rule.getEndTime()), duration));
            }

            for (var start : starts) {
                var end = start.plusMinutes(duration);
                if (agenda.isAvailable(offering.getId(), start, end))
                    result.add(new Slot(offering.getId(), professional.getName(), start, end));
            }
        }
        return result.stream().sorted(Comparator.comparing(Slot::startsAt)
                .thenComparing(Slot::professionalName).thenComparing(Slot::professionalServiceId)).toList();
    }

    private static void addCandidates(TreeSet<LocalDateTime> starts, LocalDateTime from,
            LocalDateTime until, int durationMinutes) {
        if (!from.toLocalDate().equals(until.toLocalDate()) || durationMinutes <= 0) return;
        for (var start = from; !start.plusMinutes(durationMinutes).isAfter(until);
                start = start.plusMinutes(durationMinutes)) starts.add(start);
    }
}
