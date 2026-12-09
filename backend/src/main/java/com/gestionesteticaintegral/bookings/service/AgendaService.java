package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.AgendaSnapshot;
import com.gestionesteticaintegral.domain.AgendaConfiguration;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.AgendaBookingRepository;
import com.gestionesteticaintegral.repository.AgendaRepository;
import com.gestionesteticaintegral.repository.ProfessionalAvailabilityRepository;
import com.gestionesteticaintegral.repository.ProfessionalBlockRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.RecurringServiceAvailabilityRepository;
import com.gestionesteticaintegral.repository.ServiceAvailabilityRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;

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

    public static List<BookingStatus> activeStatuses() { return ACTIVE; }

    private enum Availability { AVAILABLE, RESTRICTED, OCCUPIED }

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
        // Solo se consideran las reservas actuales y futuras. La antelación mínima no invalida una reserva existente.
        for (var booking : bookings.overlapping(now, LocalDateTime.of(9999, 12, 31, 23, 59), ACTIVE)) {
            var offering = booking.getProfessionalService();
            var serviceId = offering.getTreatmentService().getId();
            boolean permitted = AgendaRules.centrePermits(definition, offering.getTreatmentService().isSpecialDay(),
                    offering.getAvailabilityMode() == AvailabilityMode.SPECIFIC_WINDOWS, serviceId,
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
            // Los primeros guardados concurrentes todavía no tienen una fila que bloquear. Solo una PK duplicada representa un conflicto de edición.
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (firstSave && cause instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()))
                    throw new ConflictException("AGENDA_CHANGED", "La agenda cambió. Recargá los datos antes de guardar");
            }
            throw exception;
        }
    }

    /** Consulta previa de CU01. CU02 vuelve a validar el horario seleccionado antes de guardar la reserva. */
    public boolean isAvailable(UUID professionalServiceId, LocalDateTime start, LocalDateTime end) {
        var snapshot = get();
        return snapshot.version() >= 0
                && bookingAvailability(snapshot.definition(), professionalServiceId, start, end) == Availability.AVAILABLE;
    }

    /** Las clientas solo eligen los inicios que se ofrecen: hora en punto o bloques de la Jornada Especial. */
    private boolean offeredStart(AgendaDefinition definition, UUID professionalServiceId, LocalDateTime start) {
        if (professionalServiceId == null || start == null) return false;
        return offerings.findById(professionalServiceId).map(offering -> {
            var treatment = offering.getTreatmentService();
            return AgendaRules.alignedStart(definition, treatment.isSpecialDay(), blockMinutes(treatment), start);
        }).orElse(false);
    }

    private static int blockMinutes(com.gestionesteticaintegral.domain.TreatmentService treatment) {
        return treatment.getDurationMinutes() + treatment.getWaitingMinutes();
    }

    /** Serializa la continuación del pago con la creación de reservas y las modificaciones de agenda. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void lockForPaymentProcessing() { repository.lockConfiguration(); }

    /** CU02: se llama dentro de la transacción que crea la reserva. El bloqueo de la configuración del centro
     * serializa la creación de reservas entre sí y con las modificaciones de agenda. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void requireAvailableForBooking(UUID professionalServiceId, LocalDateTime start, LocalDateTime end) {
        var definition = repository.lockConfiguration().orElseThrow(() ->
                new BusinessRuleException("AGENDA_NOT_CONFIGURED", "La agenda aún no está configurada")).getDefinition();
        if (bookingAvailability(definition, professionalServiceId, start, end) != Availability.AVAILABLE)
            throw new ConflictException("SLOT_UNAVAILABLE", "El profesional no está disponible en el horario seleccionado");
    }

    void validateStaffRegistrationSlot(UUID professionalServiceId, LocalDateTime start, LocalDateTime end) {
        var snapshot = get();
        if (snapshot.version() < 0)
            throw new BusinessRuleException("AGENDA_NOT_CONFIGURED", "La agenda aún no está configurada");
        var availability = bookingAvailability(snapshot.definition(), professionalServiceId, start, end);
        if (availability == Availability.RESTRICTED)
            throw new ConflictException("SLOT_RESTRICTED", "El horario está bloqueado o restringido para este servicio");
        if (availability == Availability.OCCUPIED)
            throw new ConflictException("SLOT_UNAVAILABLE", "El horario seleccionado ya está ocupado");
    }

    private Availability bookingAvailability(AgendaDefinition definition, UUID professionalServiceId,
            LocalDateTime start, LocalDateTime end) {
        return offeredStart(definition, professionalServiceId, start)
                ? availability(definition, professionalServiceId, start, end, true, null) : Availability.RESTRICTED;
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void requireAvailableForReschedule(Booking booking, LocalDateTime start, LocalDateTime end) {
        var definition = repository.lockConfiguration().orElseThrow(() ->
                new BusinessRuleException("AGENDA_NOT_CONFIGURED", "La agenda aún no está configurada")).getDefinition();
        var availability = availability(definition, booking.getProfessionalService().getId(),
                start, end, true, booking.getId());
        if (availability == Availability.RESTRICTED)
            throw new ConflictException("SLOT_RESTRICTED", "El horario está bloqueado o restringido para este servicio");
        if (availability == Availability.OCCUPIED)
            throw new ConflictException("SLOT_UNAVAILABLE", "El horario seleccionado ya está ocupado");
    }

    /** Revalida una reserva pagada cuya retención venció. Se siguen considerando los horarios y conflictos,
     * pero la antelación mínima habitual no debe descartar un pago ya cobrado. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public boolean availableForLatePayment(UUID professionalServiceId, LocalDateTime start,
            LocalDateTime end) {
        var configuration = repository.lockConfiguration().orElse(null);
        return configuration != null && start != null && start.isAfter(LocalDateTime.now(agendaClock))
                && available(configuration.getDefinition(), professionalServiceId, start, end, false);
    }

    private boolean available(AgendaDefinition definition, UUID professionalServiceId,
            LocalDateTime start, LocalDateTime end, boolean enforceAdvance) {
        return available(definition, professionalServiceId, start, end, enforceAdvance, null);
    }

    private boolean available(AgendaDefinition definition, UUID professionalServiceId,
            LocalDateTime start, LocalDateTime end, boolean enforceAdvance, UUID excludedBookingId) {
        return availability(definition, professionalServiceId, start, end, enforceAdvance, excludedBookingId)
                == Availability.AVAILABLE;
    }

    private Availability availability(AgendaDefinition definition, UUID professionalServiceId,
            LocalDateTime start, LocalDateTime end, boolean enforceAdvance, UUID excludedBookingId) {
        if (professionalServiceId == null || start == null || end == null || !start.isBefore(end))
            return Availability.RESTRICTED;
        var offering = offerings.findById(professionalServiceId).orElse(null);
        if (offering == null || !offering.isEnabled()
                || !offering.getTreatmentService().isPublished()
                || offering.getProfessional().getUser().getStatus() != UserStatus.ACTIVE
                || !offering.getProfessional().getUser().getRole().canBeProfessional())
            return Availability.RESTRICTED;
        var treatment = offering.getTreatmentService();
        if (!start.plusMinutes(treatment.getDurationMinutes()).equals(end)
                || (enforceAdvance && !AgendaRules.meetsAdvance(definition, start, agendaClock)))
            return Availability.RESTRICTED;

        boolean centrePermits = AgendaRules.centrePermits(definition, treatment.isSpecialDay(),
                offering.getAvailabilityMode() == AvailabilityMode.SPECIFIC_WINDOWS, treatment.getId(), start, end);
        // La Jornada Especial habilita su propio horario: no depende del horario habitual del profesional.
        if (!centrePermits || (!treatment.isSpecialDay() && !professionalScheduleCovers(definition, offering, start, end)))
            return Availability.RESTRICTED;

        var professional = offering.getProfessional();
        var occupiedUntil = end.plusMinutes(treatment.getWaitingMinutes());
        if (!blocks.overlapping(professional, start, occupiedUntil).isEmpty())
            return Availability.RESTRICTED;
        if (datedSchedules.exclusiveForProfessional(professional, start, end).stream()
                .anyMatch(window -> otherPublishedOffering(window.getProfessionalService(), offering)))
            return Availability.RESTRICTED;
        if (recurringSpecialSchedules.exclusiveForProfessionalOn(professional,
                start.getDayOfWeek().getValue(), start.toLocalDate()).stream()
                .filter(rule -> rule.occursOn(start.toLocalDate()))
                .anyMatch(rule -> otherPublishedOffering(rule.getProfessionalService(), offering)
                        && start.toLocalTime().isBefore(rule.getEndTime())
                        && rule.getStartTime().isBefore(end.toLocalTime())))
            return Availability.RESTRICTED;
        // Busca hacia atrás según la espera máxima configurable y compara los intervalos de ocupación exactos.
        var occupied = bookings.overlappingForProfessional(professional.getId(), start.minusDays(1), occupiedUntil, ACTIVE,
                LocalDateTime.now(agendaClock))
                .stream().filter(booking -> !booking.getId().equals(excludedBookingId))
                .anyMatch(booking -> booking.getEndsAt().plusMinutes(
                        booking.getProfessionalService().getTreatmentService().getWaitingMinutes()).isAfter(start));
        return occupied ? Availability.OCCUPIED : Availability.AVAILABLE;
    }

    private boolean professionalScheduleCovers(AgendaDefinition definition, ProfessionalService offering,
            LocalDateTime start, LocalDateTime end) {
        return scheduleCovers(professionalWindows(definition, offering, start, end), start, end);
    }

    private static boolean scheduleCovers(List<Window> windows, LocalDateTime start, LocalDateTime end) {
        LocalDateTime covered = start;
        for (var window : windows.stream().sorted(Comparator.comparing(Window::start)).toList()) {
            if (window.start().isAfter(covered)) break;
            if (window.end().isAfter(covered)) covered = window.end();
            if (!covered.isBefore(end)) return true;
        }
        return false;
    }

    /**
     * Genera los inicios ofrecidos a las clientas. Servicios habituales: cada hora en punto dentro de las franjas del profesional.
     * Servicios de Jornada Especial: bloques de su duración más la espera, desde el inicio de cada jornada del día.
     */
    public List<LocalDateTime> availableStarts(ProfessionalService offering, LocalDate date) {
        return starts(offering, date, null, true);
    }

    /** Reprogramación por el personal: los servicios habituales conservan pasos de 15 minutos. */
    public List<LocalDateTime> availableStarts(ProfessionalService offering, LocalDate date, UUID excludedBookingId) {
        return starts(offering, date, excludedBookingId, false);
    }

    /** Reprogramación de la clienta: la misma grilla que al reservar, sin contar su propia reserva. */
    public List<LocalDateTime> availableStartsForClient(ProfessionalService offering, LocalDate date, UUID excludedBookingId) {
        return starts(offering, date, excludedBookingId, true);
    }

    private List<LocalDateTime> starts(ProfessionalService offering, LocalDate date, UUID excludedBookingId,
            boolean onTheHour) {
        var snapshot = get();
        if (snapshot.version() < 0) return List.of();
        return candidateStarts(snapshot.definition(), offering, date, onTheHour).stream()
                .filter(start -> available(snapshot.definition(), offering.getId(), start,
                        start.plusMinutes(offering.getTreatmentService().getDurationMinutes()), true, excludedBookingId))
                .toList();
    }

    List<LocalDateTime> startsForAgenda(AgendaDefinition definition, ProfessionalService offering,
            LocalDate date, LocalDateTime now) {
        var treatment = offering.getTreatmentService();
        var user = offering.getProfessional().getUser();
        if (!treatment.isPublished() || user.getStatus() != UserStatus.ACTIVE || !user.getRole().canBeProfessional())
            return List.of();
        var candidates = candidateStarts(definition, offering, date, true);
        if (candidates.isEmpty()) return List.of();
        var dayStart = date.atStartOfDay();
        var dayEnd = date.plusDays(1).atStartOfDay().plusMinutes(blockMinutes(treatment));
        var professional = offering.getProfessional();
        // Carga los cruces del día una vez por oferta y reutiliza los intervalos en todos sus inicios.
        var professionalBlocks = blocks.overlapping(professional, dayStart, dayEnd);
        var dated = datedSchedules.exclusiveForProfessional(professional, dayStart, dayEnd).stream()
                .filter(window -> otherPublishedOffering(window.getProfessionalService(), offering)).toList();
        var recurring = recurringSpecialSchedules.exclusiveForProfessionalOn(professional,
                date.getDayOfWeek().getValue(), date).stream().filter(rule -> rule.occursOn(date))
                .filter(rule -> otherPublishedOffering(rule.getProfessionalService(), offering)).toList();
        var occupied = bookings.overlappingForProfessional(professional.getId(), dayStart.minusDays(1), dayEnd,
                STAFF_OCCUPANCY, now).stream().filter(booking -> !BookingHoldExpirationService.EXPIRABLE
                        .contains(booking.getStatus()) || booking.getHeldUntil() != null).toList();
        var windows = treatment.isSpecialDay() ? List.<Window>of()
                : professionalWindows(definition, offering, dayStart, dayEnd);

        return candidates.stream().filter(start -> {
            var end = start.plusMinutes(treatment.getDurationMinutes());
            var occupiedUntil = end.plusMinutes(treatment.getWaitingMinutes());
            return AgendaRules.centrePermits(definition, treatment.isSpecialDay(),
                    offering.getAvailabilityMode() == AvailabilityMode.SPECIFIC_WINDOWS, treatment.getId(), start, end)
                    && (treatment.isSpecialDay() || scheduleCovers(windows, start, end))
                    && professionalBlocks.stream().noneMatch(block -> overlaps(start, occupiedUntil,
                            block.getStartsAt(), block.getEndsAt()))
                    && dated.stream().noneMatch(window -> overlaps(start, end, window.getStartsAt(), window.getEndsAt()))
                    && recurring.stream().noneMatch(rule -> overlaps(start, end,
                            date.atTime(rule.getStartTime()), date.atTime(rule.getEndTime())))
                    && occupied.stream().noneMatch(booking -> overlaps(start, occupiedUntil, booking.getStartsAt(),
                            booking.getEndsAt().plusMinutes(
                                    booking.getProfessionalService().getTreatmentService().getWaitingMinutes())));
        }).toList();
    }

    private static final List<BookingStatus> STAFF_OCCUPANCY = java.util.stream.Stream.concat(ACTIVE.stream(),
            java.util.stream.Stream.of(BookingStatus.ATTENDED, BookingStatus.NO_SHOW)).toList();

    private static boolean otherPublishedOffering(ProfessionalService candidate, ProfessionalService offering) {
        return !candidate.getId().equals(offering.getId()) && candidate.isEnabled()
                && candidate.getTreatmentService().isPublished();
    }

    private static boolean overlaps(LocalDateTime start, LocalDateTime end,
            LocalDateTime otherStart, LocalDateTime otherEnd) {
        return start.isBefore(otherEnd) && otherStart.isBefore(end);
    }

    private List<LocalDateTime> candidateStarts(AgendaDefinition definition, ProfessionalService offering,
            LocalDate date, boolean onTheHour) {
        var candidates = new java.util.TreeSet<LocalDateTime>();
        var startOfDay = date.atStartOfDay();
        var endOfDay = date.plusDays(1).atStartOfDay();
        var treatment = offering.getTreatmentService();
        if (treatment.isSpecialDay()) {
            for (var day : AgendaRules.specialDaysOn(definition, date)) {
                var limit = LocalDateTime.of(date, day.endTime());
                for (var start = LocalDateTime.of(date, day.startTime()); start.isBefore(limit);
                        start = start.plusMinutes(blockMinutes(treatment))) candidates.add(start);
            }
        } else {
            for (var window : professionalWindows(definition, offering, startOfDay, endOfDay)) {
                var start = window.start().isBefore(startOfDay) ? startOfDay : window.start();
                if (onTheHour && (start.getMinute() != 0 || start.getSecond() != 0 || start.getNano() != 0))
                    start = start.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1);
                var limit = window.end().isBefore(endOfDay) ? window.end() : endOfDay;
                for (; start.isBefore(limit); start = start.plusMinutes(onTheHour ? 60 : 15)) candidates.add(start);
            }
        }
        return List.copyOf(candidates);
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
