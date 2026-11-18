package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.AgendaSnapshot;

import com.gestionesteticaintegral.domain.AgendaConfiguration;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.repository.AgendaBookingRepository;
import com.gestionesteticaintegral.repository.AgendaRepository;

import java.time.*;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.shared.exception.*;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AgendaService {
    private final AgendaRepository repository;
    private final AgendaBookingRepository bookings;
    private final TreatmentServiceRepository services;
    private final ProfessionalServiceRepository offerings;
    private final ProfessionalAvailabilityRepository recurringSchedules;
    private final ServiceAvailabilityRepository datedSchedules;
    private final RecurringServiceAvailabilityRepository recurringSpecialSchedules;
    private final ProfessionalBlockRepository blocks;
    private final Clock agendaClock;
    @Value("${app.business-rules.minimum-booking-advance-days:1}") private int defaultAdvanceDays;

    static final List<BookingStatus> ACTIVE = List.of(BookingStatus.PENDING_PAYMENT,
            BookingStatus.PENDING_TRANSFER_VALIDATION, BookingStatus.PENDING_CASH_APPROVAL, BookingStatus.PENDING_ADMIN_APPROVAL,
            BookingStatus.CONFIRMED, BookingStatus.PENDING_ATTENDANCE_CONFIRMATION);

    private record Window(LocalDateTime start, LocalDateTime end) { }

    public AgendaSnapshot get() {
        return repository.findById(1L).map(this::snapshot)
                .orElseGet(() -> new AgendaSnapshot(-1, AgendaDefinition.empty(defaultAdvanceDays)));
    }

    @Transactional
    public AgendaSnapshot replace(long expectedVersion, AgendaDefinition definition) {
        var current = repository.lockConfiguration().orElse(null);
        if ((current == null ? -1 : current.getVersion()) != expectedVersion)
            throw new ConflictException("AGENDA_CHANGED", "La agenda cambió. Recargá los datos antes de guardar");
        AgendaRules.validate(definition);
        var allowed = definition.restrictions().stream().flatMap(r -> r.serviceIds().stream()).collect(java.util.stream.Collectors.toSet());
        var published = services.findAllById(allowed);
        if (published.size() != allowed.size() || published.stream().anyMatch(service -> !service.isPublished()))
            throw new BusinessRuleException("UNAVAILABLE_SERVICES", "La restricción solo admite servicios publicados existentes");

        var now = LocalDateTime.now(agendaClock);
        // Only future/current reservations matter. Lead time never invalidates an existing reservation.
        for (var booking : bookings.overlapping(now, LocalDateTime.of(9999, 12, 31, 23, 59), ACTIVE)) {
            var offering = booking.getProfessionalService();
            var serviceId = offering.getTreatmentService().getId();
            boolean permitted = offering.getAvailabilityMode() == AvailabilityMode.SPECIFIC_WINDOWS
                    ? AgendaRules.permitsRestrictions(definition, serviceId,
                            booking.getStartsAt(), booking.getEndsAt())
                    : AgendaRules.permits(definition, serviceId,
                            booking.getStartsAt(), booking.getEndsAt());
            if (!permitted)
                throw new ConflictException("EXISTING_BOOKINGS",
                        "La configuración afecta reservas vigentes. Modificá el período o cancelá; no se alteraron las reservas");
        }
        boolean firstSave = current == null;
        if (firstSave) current = new AgendaConfiguration(definition);
        else current.replace(definition);
        try {
            return snapshot(repository.saveAndFlush(current));
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            // Concurrent first saves have no row to lock yet. Only a duplicate PK is an edit conflict.
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (firstSave && cause instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()))
                    throw new ConflictException("AGENDA_CHANGED", "La agenda cambió. Recargá los datos antes de guardar");
            }
            throw exception;
        }
    }

    /** CU01 preview. Recheck a selected slot in CU02 before inserting a booking. */
    public boolean isAvailable(UUID professionalServiceId, LocalDateTime start, LocalDateTime end) {
        var snapshot = get();
        return snapshot.version() >= 0
                && available(snapshot.definition(), professionalServiceId, start, end);
    }

    /** Serializes payment continuation with reservation writers and agenda edits. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void lockForPaymentProcessing() { repository.lockConfiguration(); }

    /** CU02: call inside the booking insertion transaction. The centre configuration lock
     * serializes reservation writers with each other and with agenda edits. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void requireAvailableForBooking(UUID professionalServiceId, LocalDateTime start, LocalDateTime end) {
        var definition = repository.lockConfiguration().orElseThrow(() ->
                new BusinessRuleException("AGENDA_NOT_CONFIGURED", "La agenda aún no está configurada")).getDefinition();
        if (!available(definition, professionalServiceId, start, end))
            throw new ConflictException("SLOT_UNAVAILABLE", "El profesional no está disponible en el horario seleccionado");
    }

    /** Rechecks a paid booking after its hold expired. Existing schedules and conflicts still
     * apply, but the normal advance notice must not discard a payment already collected. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public boolean availableForLatePayment(UUID professionalServiceId, LocalDateTime start,
            LocalDateTime end) {
        var configuration = repository.lockConfiguration().orElse(null);
        return configuration != null && start != null && start.isAfter(LocalDateTime.now(agendaClock))
                && available(configuration.getDefinition(), professionalServiceId, start, end, false);
    }

    private boolean available(AgendaDefinition definition, UUID professionalServiceId,
            LocalDateTime start, LocalDateTime end) {
        return available(definition, professionalServiceId, start, end, true);
    }

    private boolean available(AgendaDefinition definition, UUID professionalServiceId,
            LocalDateTime start, LocalDateTime end, boolean enforceAdvance) {
        if (professionalServiceId == null || start == null || end == null || !start.isBefore(end))
            return false;
        var offering = offerings.findById(professionalServiceId).orElse(null);
        if (offering == null || !offering.isEnabled()
                || !offering.getTreatmentService().isPublished()
                || offering.getProfessional().getUser().getStatus() != UserStatus.ACTIVE
                || !offering.getProfessional().getUser().getRole().canBeProfessional())
            return false;
        var treatment = offering.getTreatmentService();
        if (!start.plusMinutes(treatment.getDurationMinutes()).equals(end)
                || (enforceAdvance && !AgendaRules.meetsAdvance(definition, start, agendaClock)))
            return false;

        boolean centrePermits = offering.getAvailabilityMode() == AvailabilityMode.SPECIFIC_WINDOWS
                ? AgendaRules.permitsRestrictions(definition, treatment.getId(), start, end)
                : AgendaRules.permits(definition, treatment.getId(), start, end);
        if (!centrePermits || !professionalScheduleCovers(definition, offering, start, end))
            return false;

        var professional = offering.getProfessional();
        var occupiedUntil = end.plusMinutes(treatment.getWaitingMinutes());
        if (!blocks.overlapping(professional, start, occupiedUntil).isEmpty())
            return false;
        if (datedSchedules.exclusiveForProfessional(professional, start, end).stream()
                .anyMatch(window -> !window.getProfessionalService().getId().equals(offering.getId())
                        && window.getProfessionalService().isEnabled()
                        && window.getProfessionalService().getTreatmentService().isPublished()))
            return false;
        if (recurringSpecialSchedules.exclusiveForProfessionalOn(professional,
                start.getDayOfWeek().getValue(), start.toLocalDate()).stream()
                .filter(rule -> rule.occursOn(start.toLocalDate()))
                .anyMatch(rule -> !rule.getProfessionalService().getId().equals(offering.getId())
                        && rule.getProfessionalService().isEnabled()
                        && rule.getProfessionalService().getTreatmentService().isPublished()
                        && start.toLocalTime().isBefore(rule.getEndTime())
                        && rule.getStartTime().isBefore(end.toLocalTime())))
            return false;
        // Look back by the maximum configurable wait, then compare exact occupied intervals.
        return bookings.overlappingForProfessional(professional.getId(), start.minusDays(1), occupiedUntil, ACTIVE,
                LocalDateTime.now(agendaClock))
                .stream().noneMatch(booking -> booking.getEndsAt().plusMinutes(
                        booking.getProfessionalService().getTreatmentService().getWaitingMinutes()).isAfter(start));
    }

    private boolean professionalScheduleCovers(AgendaDefinition definition, ProfessionalService offering,
            LocalDateTime start, LocalDateTime end) {
        List<Window> windows = professionalWindows(definition, offering, start, end);
        LocalDateTime covered = start;
        for (var window : windows.stream().sorted(Comparator.comparing(Window::start)).toList()) {
            if (window.start().isAfter(covered)) break;
            if (window.end().isAfter(covered)) covered = window.end();
            if (!covered.isBefore(end)) return true;
        }
        return false;
    }

    /** Slots every 15 minutes from each configured professional window's start. */
    public List<LocalDateTime> availableStarts(ProfessionalService offering, LocalDate date) {
        var snapshot = get();
        if (snapshot.version() < 0) return List.of();
        var candidates = new java.util.TreeSet<LocalDateTime>();
        var startOfDay = date.atStartOfDay();
        var endOfDay = date.plusDays(1).atStartOfDay();
        for (var window : professionalWindows(snapshot.definition(), offering, startOfDay, endOfDay)) {
            var start = window.start().isBefore(startOfDay) ? startOfDay : window.start();
            var limit = window.end().isBefore(endOfDay) ? window.end() : endOfDay;
            for (; start.isBefore(limit); start = start.plusMinutes(15)) candidates.add(start);
        }
        return candidates.stream().filter(start -> available(snapshot.definition(), offering.getId(),
                start, start.plusMinutes(offering.getTreatmentService().getDurationMinutes()))).toList();
    }

    private List<Window> professionalWindows(AgendaDefinition definition, ProfessionalService offering,
            LocalDateTime start, LocalDateTime end) {
        List<Window> windows;
        if (offering.getAvailabilityMode() == AvailabilityMode.CENTER_HOURS) {
            var date = start.toLocalDate();
            windows = definition.weeklySlots().stream()
                    .filter(slot -> slot.weekday() == date.getDayOfWeek().getValue())
                    .map(slot -> new Window(LocalDateTime.of(date, slot.startTime()),
                            LocalDateTime.of(date, slot.endTime())))
                    .toList();
        } else if (offering.getAvailabilityMode() == AvailabilityMode.GENERAL) {
            var date = start.toLocalDate();
            windows = recurringSchedules.findByProfessionalAndEnabledTrue(offering.getProfessional()).stream()
                    .filter(schedule -> schedule.getWeekday() == start.getDayOfWeek()
                            && !date.isBefore(schedule.getEffectiveFrom())
                            && (schedule.getEffectiveUntil() == null
                                    || !date.isAfter(schedule.getEffectiveUntil())))
                    .map(schedule -> new Window(LocalDateTime.of(date, schedule.getStartTime()),
                            LocalDateTime.of(date, schedule.getEndTime())))
                    .toList();
        } else {
            var dated = datedSchedules.publishedForOffering(offering, start, end).stream()
                    .map(schedule -> new Window(schedule.getStartsAt(), schedule.getEndsAt()));
            var weekly = recurringSpecialSchedules.publishedForOfferingOn(offering,
                    start.getDayOfWeek().getValue(), start.toLocalDate()).stream()
                    .filter(rule -> rule.occursOn(start.toLocalDate()))
                    .map(rule -> new Window(LocalDateTime.of(start.toLocalDate(), rule.getStartTime()),
                            LocalDateTime.of(start.toLocalDate(), rule.getEndTime())));
            windows = java.util.stream.Stream.concat(dated, weekly).toList();
        }
        return windows;
    }

    private AgendaSnapshot snapshot(AgendaConfiguration configuration) {
        return new AgendaSnapshot(configuration.getVersion(), configuration.getDefinition());
    }
}
