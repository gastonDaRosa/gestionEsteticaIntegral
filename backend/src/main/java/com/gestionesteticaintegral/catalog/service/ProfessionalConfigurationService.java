package com.gestionesteticaintegral.catalog.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Duration;
import java.time.DayOfWeek;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalAvailability;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.RecurringServiceAvailability;
import com.gestionesteticaintegral.domain.ServiceAvailability;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.ProfessionalAvailabilityRepository;
import com.gestionesteticaintegral.repository.ProfessionalRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.RecurringServiceAvailabilityRepository;
import com.gestionesteticaintegral.repository.ServiceAvailabilityRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;
import com.gestionesteticaintegral.repository.AgendaBookingRepository;
import com.gestionesteticaintegral.repository.AgendaRepository;

import lombok.RequiredArgsConstructor;

/** Admin configuration needed before a published treatment can be booked. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfessionalConfigurationService {
    private final UserRepository users;
    private final ProfessionalRepository professionals;
    private final TreatmentServiceRepository treatments;
    private final ProfessionalServiceRepository offerings;
    private final ProfessionalAvailabilityRepository availability;
    private final RecurringServiceAvailabilityRepository serviceWindows;
    private final ServiceAvailabilityRepository datedWindows;
    private final AgendaBookingRepository bookings;
    private final AgendaRepository centreAgenda;
    private final Clock agendaClock;

    public record StaffAccount(UUID userId, String email, String phone, Role role) { }
    public record Offering(UUID id, UUID serviceId, String serviceName, boolean enabled,
            AvailabilityMode availabilityMode, List<ServiceWeeklyWindow> weeklyWindows,
            List<ServiceDatedWindow> datedWindows) { }
    public record WeeklySlot(UUID id, int weekday, LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil, boolean enabled) { }
    public record ServiceWeeklyWindow(UUID id, int weekday, Integer weekOfMonth,
            LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil, boolean published) { }
    public record ServiceDatedWindow(UUID id, LocalDateTime startsAt, LocalDateTime endsAt,
            boolean published) { }
    public record ProfessionalView(UUID id, UUID userId, String name, String email,
            String phone, Role role, List<Offering> services, List<WeeklySlot> weeklySlots) { }

    public List<StaffAccount> eligibleStaff() {
        return users.findAll().stream()
                .filter(user -> user.getRole().canBeProfessional() && user.getStatus() == UserStatus.ACTIVE)
                .filter(user -> !professionals.existsByUserId(user.getId()))
                .map(user -> new StaffAccount(user.getId(), user.getEmailAccess(),
                        user.getPhone(), user.getRole()))
                .sorted(Comparator.comparing(StaffAccount::email,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    public List<ProfessionalView> list() {
        return professionals.findAll(Sort.by("name").ascending().and(Sort.by("id"))).stream()
                .map(this::view).toList();
    }

    public List<ProfessionalView> listFor(UUID userId, Role role) {
        if (role == Role.ADMIN) return list();
        if (role != Role.COLLABORATOR) return List.of();
        return professionals.findByUserId(userId).map(this::view).stream().toList();
    }

    @Transactional
    public ProfessionalView create(UUID userId, String name) {
        var user = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("La cuenta no existe"));
        if (!user.getRole().canBeProfessional() || user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("STAFF_ACCOUNT_REQUIRED",
                    "Solo una cuenta administrativa activa puede tener ficha profesional");
        }
        if (professionals.existsByUserId(userId)) {
            throw new ConflictException("PROFESSIONAL_ALREADY_EXISTS",
                    "La cuenta ya tiene una ficha profesional");
        }
        if (name == null || name.isBlank() || name.trim().length() > 150) {
            throw new BusinessRuleException("INVALID_PROFESSIONAL_NAME", "Ingresá un nombre de hasta 150 caracteres");
        }
        return view(professionals.saveAndFlush(new Professional(user, name)));
    }

    @Transactional
    public Offering assignService(UUID professionalId, UUID serviceId, AvailabilityMode requestedMode) {
        var professional = activeProfessional(professionalId);
        var mode = requestedMode == null ? AvailabilityMode.CENTER_HOURS : requestedMode;
        var treatment = treatments.findById(serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("El servicio no existe"));
        if (!treatment.isPublished()) {
            throw new BusinessRuleException("SERVICE_NOT_PUBLISHED",
                    "Publicá el servicio antes de asignarlo a un profesional");
        }
        var existing = offerings.findByProfessionalAndTreatmentService(professional, treatment);
        if (existing.isPresent()) {
            if (existing.get().isEnabled()) {
                throw new ConflictException("SERVICE_ALREADY_ASSIGNED",
                        "El profesional ya tiene asignado este servicio");
            }
            existing.get().changeAvailabilityMode(mode);
            existing.get().enable();
            offerings.flush();
            return offering(existing.get());
        }
        return offering(offerings.saveAndFlush(
                new ProfessionalService(professional, treatment, mode)));
    }

    @Transactional
    public Offering changeAvailabilityMode(UUID professionalId, UUID offeringId, AvailabilityMode mode,
            UUID actorId, Role actorRole) {
        // CU02 holds the same row while inserting a booking; serialize this change with it.
        centreAgenda.lockConfiguration();
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        if (mode == null) {
            throw new BusinessRuleException("AVAILABILITY_MODE_REQUIRED", "Seleccioná un tipo de horario");
        }
        if (offering.getAvailabilityMode() == mode) return offering(offering);
        ensureNoFutureBookings(offering);
        if (offering.getAvailabilityMode() == AvailabilityMode.SPECIFIC_WINDOWS) {
            serviceWindows.findByProfessionalServiceAndPublishedTrue(offering)
                    .forEach(RecurringServiceAvailability::unpublish);
            datedWindows.findByProfessionalService(offering).stream()
                    .filter(ServiceAvailability::isPublished).forEach(ServiceAvailability::unpublish);
        }
        offering.changeAvailabilityMode(mode);
        offerings.flush();
        return offering(offering);
    }

    @Transactional
    public Offering removeService(UUID professionalId, UUID offeringId) {
        // Preserve the offering and its windows for history and later reassignment.
        centreAgenda.lockConfiguration();
        var offering = ownedOffering(professionalId, offeringId);
        if (!offering.isEnabled()) return offering(offering);
        ensureNoFutureBookings(offering);
        serviceWindows.findByProfessionalServiceAndPublishedTrue(offering)
                .forEach(RecurringServiceAvailability::unpublish);
        datedWindows.findByProfessionalService(offering).stream()
                .filter(ServiceAvailability::isPublished).forEach(ServiceAvailability::unpublish);
        offering.disable();
        offerings.flush();
        return offering(offering);
    }

    @Transactional
    public ServiceWeeklyWindow addServiceWeeklyWindow(UUID professionalId, UUID offeringId,
            int weekday, Integer weekOfMonth, LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil, UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        if (!offering.isEnabled() || offering.getAvailabilityMode() != AvailabilityMode.SPECIFIC_WINDOWS) {
            throw new BusinessRuleException("SERVICE_REQUIRES_OWN_HOURS",
                    "Este servicio no utiliza un horario propio");
        }
        validateServiceHours(offering, weekday, weekOfMonth, startTime, endTime,
                effectiveFrom, effectiveUntil);
        requireNoWeeklyOverlap(offering, null, weekday, weekOfMonth, startTime, endTime,
                effectiveFrom, effectiveUntil);
        var window = new RecurringServiceAvailability(offering, DayOfWeek.of(weekday), weekOfMonth,
                startTime, endTime, effectiveFrom, effectiveUntil, false);
        window.publish();
        return serviceWeeklyWindow(serviceWindows.saveAndFlush(window));
    }

    @Transactional
    public ServiceWeeklyWindow updateServiceWeeklyWindow(UUID professionalId, UUID offeringId,
            UUID windowId, int weekday, Integer weekOfMonth, LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil, UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        var window = weeklyWindow(offering, windowId);
        validateServiceHours(offering, weekday, weekOfMonth, startTime, endTime,
                effectiveFrom, effectiveUntil);
        if (window.isPublished()) ensureNoFutureBookings(offering);
        boolean republish = window.isPublished();
        window.unpublish();
        requireNoWeeklyOverlap(offering, windowId, weekday, weekOfMonth, startTime, endTime,
                effectiveFrom, effectiveUntil);
        window.changeRule(DayOfWeek.of(weekday), weekOfMonth, startTime, endTime,
                effectiveFrom, effectiveUntil, window.isExclusiveForProfessional());
        if (republish) window.publish();
        serviceWindows.flush();
        return serviceWeeklyWindow(window);
    }

    @Transactional
    public ServiceWeeklyWindow setServiceWeeklyWindowPublished(UUID professionalId, UUID offeringId,
            UUID windowId, boolean published, UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        var window = weeklyWindow(offering, windowId);
        if (window.isPublished() == published) return serviceWeeklyWindow(window);
        if (published) {
            if (offering.getAvailabilityMode() != AvailabilityMode.SPECIFIC_WINDOWS)
                throw new BusinessRuleException("SERVICE_REQUIRES_OWN_HOURS", "Activá el horario propio del servicio");
            requireNoWeeklyOverlap(offering, windowId, window.getWeekday().getValue(),
                    window.getWeekOfMonth(),
                    window.getStartTime(), window.getEndTime(), window.getEffectiveFrom(),
                    window.getEffectiveUntil());
            window.publish();
        } else {
            ensureNoFutureBookings(offering);
            window.unpublish();
        }
        serviceWindows.flush();
        return serviceWeeklyWindow(window);
    }

    @Transactional
    public void deleteServiceWeeklyWindow(UUID professionalId, UUID offeringId, UUID windowId,
            UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        var window = weeklyWindow(offering, windowId);
        if (window.isPublished()) ensureNoFutureBookings(offering);
        serviceWindows.delete(window);
        serviceWindows.flush();
    }

    @Transactional
    public ServiceDatedWindow addDatedWindow(UUID professionalId, UUID offeringId,
            LocalDateTime startsAt, LocalDateTime endsAt, UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        validateDatedWindow(offering, startsAt, endsAt);
        requireNoDatedOverlap(offering, null, startsAt, endsAt);
        var window = new ServiceAvailability(offering, startsAt, endsAt, false);
        window.publish();
        return datedWindow(datedWindows.saveAndFlush(window));
    }

    @Transactional
    public ServiceDatedWindow updateDatedWindow(UUID professionalId, UUID offeringId, UUID windowId,
            LocalDateTime startsAt, LocalDateTime endsAt, UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        var window = datedWindow(offering, windowId);
        validateDatedWindow(offering, startsAt, endsAt);
        if (window.isPublished()) ensureNoFutureBookings(offering);
        boolean republish = window.isPublished();
        window.unpublish();
        requireNoDatedOverlap(offering, windowId, startsAt, endsAt);
        window.reschedule(startsAt, endsAt);
        if (republish) window.publish();
        datedWindows.flush();
        return datedWindow(window);
    }

    @Transactional
    public ServiceDatedWindow setDatedWindowPublished(UUID professionalId, UUID offeringId,
            UUID windowId, boolean published, UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        var window = datedWindow(offering, windowId);
        if (window.isPublished() == published) return datedWindow(window);
        if (published) {
            if (offering.getAvailabilityMode() != AvailabilityMode.SPECIFIC_WINDOWS)
                throw new BusinessRuleException("SERVICE_REQUIRES_OWN_HOURS", "Activá el horario propio del servicio");
            requireNoDatedOverlap(offering, windowId, window.getStartsAt(), window.getEndsAt());
            window.publish();
        } else {
            ensureNoFutureBookings(offering);
            window.unpublish();
        }
        datedWindows.flush();
        return datedWindow(window);
    }

    @Transactional
    public void deleteDatedWindow(UUID professionalId, UUID offeringId, UUID windowId,
            UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId, actorId, actorRole);
        var window = datedWindow(offering, windowId);
        if (window.isPublished()) ensureNoFutureBookings(offering);
        datedWindows.delete(window);
        datedWindows.flush();
    }

    @Transactional
    public WeeklySlot addWeeklySlot(UUID professionalId, int weekday, LocalTime startTime,
            LocalTime endTime, LocalDate effectiveFrom, LocalDate effectiveUntil,
            UUID actorId, Role actorRole) {
        var professional = activeProfessional(professionalId);
        requireEditor(professional, actorId, actorRole);
        if (weekday < 1 || weekday > 7 || startTime == null || endTime == null
                || !startTime.isBefore(endTime) || effectiveFrom == null
                || (effectiveUntil != null && effectiveUntil.isBefore(effectiveFrom))) {
            throw new BusinessRuleException("INVALID_PROFESSIONAL_HOURS",
                    "Revisá el día, el orden de las horas y la vigencia del horario");
        }
        boolean overlaps = availability.findByProfessionalAndEnabledTrue(professional).stream()
                .anyMatch(slot -> slot.getWeekday().getValue() == weekday
                        && startTime.isBefore(slot.getEndTime()) && slot.getStartTime().isBefore(endTime)
                        && dateRangesOverlap(effectiveFrom, effectiveUntil,
                                slot.getEffectiveFrom(), slot.getEffectiveUntil()));
        if (overlaps) {
            throw new ConflictException("PROFESSIONAL_HOURS_OVERLAP",
                    "El profesional ya tiene un horario superpuesto en ese período");
        }
        var slot = new ProfessionalAvailability(professional, DayOfWeek.of(weekday),
                startTime, endTime, effectiveFrom, effectiveUntil);
        return weeklySlot(availability.saveAndFlush(slot));
    }

    @Transactional
    public WeeklySlot updateWeeklySlot(UUID professionalId, UUID slotId, int weekday,
            LocalTime startTime, LocalTime endTime, LocalDate effectiveFrom,
            LocalDate effectiveUntil, UUID actorId, Role actorRole) {
        var professional = activeProfessional(professionalId);
        requireEditor(professional, actorId, actorRole);
        var slot = professionalSlot(professional, slotId);
        validateProfessionalHours(weekday, startTime, endTime, effectiveFrom, effectiveUntil);
        if (slot.isEnabled()) ensureNoFutureGeneralBookings(professional);
        requireNoProfessionalOverlap(professional, slotId, weekday, startTime, endTime,
                effectiveFrom, effectiveUntil);
        slot.updateSchedule(DayOfWeek.of(weekday), startTime, endTime, effectiveFrom, effectiveUntil);
        availability.flush();
        return weeklySlot(slot);
    }

    @Transactional
    public WeeklySlot setWeeklySlotEnabled(UUID professionalId, UUID slotId, boolean enabled,
            UUID actorId, Role actorRole) {
        var professional = activeProfessional(professionalId);
        requireEditor(professional, actorId, actorRole);
        var slot = professionalSlot(professional, slotId);
        if (slot.isEnabled() == enabled) return weeklySlot(slot);
        if (enabled) {
            requireNoProfessionalOverlap(professional, slotId, slot.getWeekday().getValue(),
                    slot.getStartTime(), slot.getEndTime(), slot.getEffectiveFrom(), slot.getEffectiveUntil());
            slot.enable();
        } else {
            ensureNoFutureGeneralBookings(professional);
            slot.disable();
        }
        availability.flush();
        return weeklySlot(slot);
    }

    @Transactional
    public void deleteWeeklySlot(UUID professionalId, UUID slotId, UUID actorId, Role actorRole) {
        var professional = activeProfessional(professionalId);
        requireEditor(professional, actorId, actorRole);
        var slot = professionalSlot(professional, slotId);
        if (slot.isEnabled()) ensureNoFutureGeneralBookings(professional);
        availability.delete(slot);
        availability.flush();
    }

    private static boolean dateRangesOverlap(LocalDate leftStart, LocalDate leftEnd,
            LocalDate rightStart, LocalDate rightEnd) {
        return (leftEnd == null || !leftEnd.isBefore(rightStart))
                && (rightEnd == null || !rightEnd.isBefore(leftStart));
    }

    private void ensureNoFutureBookings(ProfessionalService offering) {
        // CU02 locks the same agenda row when saving a booking.
        centreAgenda.lockConfiguration();
        if (bookings.hasActiveFutureForOffering(offering.getId(), LocalDateTime.now(agendaClock),
                activeBookingStatuses())) {
            throw new ConflictException("EXISTING_BOOKINGS",
                    "Hay reservas futuras vigentes para este servicio. Resolvelas antes de cambiar su horario");
        }
    }

    private void ensureNoFutureGeneralBookings(Professional professional) {
        centreAgenda.lockConfiguration();
        if (bookings.hasActiveFutureForProfessionalMode(professional.getId(), AvailabilityMode.GENERAL,
                LocalDateTime.now(agendaClock), activeBookingStatuses())) {
            throw new ConflictException("EXISTING_BOOKINGS",
                    "Hay reservas futuras vigentes del profesional. Resolvelas antes de cambiar su horario");
        }
    }

    private static List<BookingStatus> activeBookingStatuses() {
        return List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.PENDING_TRANSFER_VALIDATION,
                BookingStatus.PENDING_CASH_APPROVAL, BookingStatus.PENDING_ADMIN_APPROVAL, BookingStatus.CONFIRMED,
                BookingStatus.PENDING_ATTENDANCE_CONFIRMATION);
    }

    private static void validateProfessionalHours(int weekday, LocalTime start, LocalTime end,
            LocalDate from, LocalDate until) {
        if (weekday < 1 || weekday > 7 || start == null || end == null || !start.isBefore(end)
                || from == null || (until != null && until.isBefore(from))) {
            throw new BusinessRuleException("INVALID_PROFESSIONAL_HOURS",
                    "Revisá el día, el orden de las horas y la vigencia del horario");
        }
    }

    private void requireNoProfessionalOverlap(Professional professional, UUID excludeId, int weekday,
            LocalTime start, LocalTime end, LocalDate from, LocalDate until) {
        boolean overlaps = availability.findByProfessionalAndEnabledTrue(professional).stream()
                .anyMatch(other -> !other.getId().equals(excludeId)
                        && other.getWeekday().getValue() == weekday
                        && start.isBefore(other.getEndTime()) && other.getStartTime().isBefore(end)
                        && dateRangesOverlap(from, until, other.getEffectiveFrom(), other.getEffectiveUntil()));
        if (overlaps) throw new ConflictException("PROFESSIONAL_HOURS_OVERLAP",
                "El profesional ya tiene un horario superpuesto en ese período");
    }

    private void validateServiceHours(ProfessionalService offering, int weekday,
            Integer weekOfMonth, LocalTime start,
            LocalTime end, LocalDate from, LocalDate until) {
        if (weekday < 1 || weekday > 7 || start == null || end == null || !start.isBefore(end)
                || from == null || (until != null && until.isBefore(from))
                || (weekOfMonth != null && (weekOfMonth < 1 || weekOfMonth > 5))) {
            throw new BusinessRuleException("INVALID_SERVICE_HOURS",
                    "Revisá el día, el orden de las horas y la vigencia del horario");
        }
        if (Duration.between(start, end).toMinutes() < offering.getTreatmentService().getDurationMinutes()) {
            throw new BusinessRuleException("SERVICE_HOURS_TOO_SHORT",
                    "La franja debe cubrir la duración completa del servicio");
        }
    }

    private void validateDatedWindow(ProfessionalService offering, LocalDateTime start,
            LocalDateTime end) {
        if (!offering.isEnabled() || offering.getAvailabilityMode() != AvailabilityMode.SPECIFIC_WINDOWS) {
            throw new BusinessRuleException("SERVICE_REQUIRES_OWN_HOURS", "Este servicio no utiliza un horario propio");
        }
        if (start == null || end == null || !start.isBefore(end)
                || !start.toLocalDate().equals(end.toLocalDate())) {
            throw new BusinessRuleException("INVALID_SERVICE_DATE", "Elegí una fecha y una franja válida del mismo día");
        }
        if (Duration.between(start, end).toMinutes() < offering.getTreatmentService().getDurationMinutes()) {
            throw new BusinessRuleException("SERVICE_HOURS_TOO_SHORT",
                    "La franja debe cubrir la duración completa del servicio");
        }
    }

    private void requireNoWeeklyOverlap(ProfessionalService offering, UUID excludeId, int weekday,
            Integer weekOfMonth,
            LocalTime start, LocalTime end, LocalDate from, LocalDate until) {
        boolean overlaps = serviceWindows.findByProfessionalServiceAndPublishedTrue(offering).stream()
                .anyMatch(other -> (excludeId == null || !other.getId().equals(excludeId))
                        && other.getWeekday().getValue() == weekday
                        && (weekOfMonth == null || other.getWeekOfMonth() == null
                                || weekOfMonth.equals(other.getWeekOfMonth()))
                        && start.isBefore(other.getEndTime()) && other.getStartTime().isBefore(end)
                        && dateRangesOverlap(from, until, other.getEffectiveFrom(), other.getEffectiveUntil()));
        if (overlaps) throw new ConflictException("SERVICE_HOURS_OVERLAP",
                "El servicio ya tiene una franja semanal superpuesta");
    }

    private void requireNoDatedOverlap(ProfessionalService offering, UUID excludeId,
            LocalDateTime start, LocalDateTime end) {
        boolean overlaps = datedWindows.findByProfessionalService(offering).stream()
                .anyMatch(other -> other.isPublished() && !other.getId().equals(excludeId)
                        && start.isBefore(other.getEndsAt()) && other.getStartsAt().isBefore(end));
        if (overlaps) throw new ConflictException("SERVICE_HOURS_OVERLAP",
                "El servicio ya tiene una fecha superpuesta");
    }

    private Professional activeProfessional(UUID id) {
        var professional = professionals.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El profesional no existe"));
        if (professional.getUser().getStatus() != UserStatus.ACTIVE
                || !professional.getUser().getRole().canBeProfessional()) {
            throw new BusinessRuleException("PROFESSIONAL_INACTIVE",
                    "La cuenta del profesional no está habilitada");
        }
        return professional;
    }

    private ProfessionalService ownedOffering(UUID professionalId, UUID offeringId) {
        var professional = activeProfessional(professionalId);
        var offering = offerings.findById(offeringId)
                .orElseThrow(() -> new ResourceNotFoundException("La asignación del servicio no existe"));
        if (!offering.getProfessional().getId().equals(professional.getId())) {
            throw new ResourceNotFoundException("La asignación no corresponde al profesional");
        }
        return offering;
    }

    private ProfessionalService ownedOffering(UUID professionalId, UUID offeringId,
            UUID actorId, Role actorRole) {
        var offering = ownedOffering(professionalId, offeringId);
        requireEditor(offering.getProfessional(), actorId, actorRole);
        return offering;
    }

    private static void requireEditor(Professional professional, UUID actorId, Role actorRole) {
        if (actorRole != Role.ADMIN && (actorRole != Role.COLLABORATOR
                || !professional.getUser().getId().equals(actorId))) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Solo podés modificar tus propios horarios");
        }
    }

    private RecurringServiceAvailability weeklyWindow(ProfessionalService offering, UUID windowId) {
        var window = serviceWindows.findById(windowId)
                .orElseThrow(() -> new ResourceNotFoundException("La franja semanal no existe"));
        if (!window.getProfessionalService().getId().equals(offering.getId()))
            throw new ResourceNotFoundException("La franja no pertenece a este servicio");
        return window;
    }

    private ServiceAvailability datedWindow(ProfessionalService offering, UUID windowId) {
        var window = datedWindows.findById(windowId)
                .orElseThrow(() -> new ResourceNotFoundException("La fecha del servicio no existe"));
        if (!window.getProfessionalService().getId().equals(offering.getId()))
            throw new ResourceNotFoundException("La fecha no pertenece a este servicio");
        return window;
    }

    private ProfessionalAvailability professionalSlot(Professional professional, UUID slotId) {
        var slot = availability.findById(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("El horario habitual no existe"));
        if (!slot.getProfessional().getId().equals(professional.getId()))
            throw new ResourceNotFoundException("El horario no pertenece al profesional");
        return slot;
    }

    private ProfessionalView view(Professional professional) {
        var user = professional.getUser();
        var services = offerings.findByProfessional(professional).stream()
                .map(this::offering)
                .sorted(Comparator.comparing(Offering::serviceName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        var slots = availability.findByProfessional(professional).stream()
                .map(ProfessionalConfigurationService::weeklySlot)
                .sorted(Comparator.comparingInt(WeeklySlot::weekday)
                        .thenComparing(WeeklySlot::startTime))
                .toList();
        return new ProfessionalView(professional.getId(), user.getId(), professional.getName(),
                user.getEmailAccess(), user.getPhone(), user.getRole(), services, slots);
    }

    private Offering offering(ProfessionalService value) {
        var windows = serviceWindows.findByProfessionalService(value).stream()
                .map(ProfessionalConfigurationService::serviceWeeklyWindow)
                .sorted(Comparator.comparingInt(ServiceWeeklyWindow::weekday)
                        .thenComparing(ServiceWeeklyWindow::startTime)).toList();
        var dates = datedWindows.findByProfessionalService(value).stream()
                .map(ProfessionalConfigurationService::datedWindow)
                .sorted(Comparator.comparing(ServiceDatedWindow::startsAt)).toList();
        return new Offering(value.getId(), value.getTreatmentService().getId(),
                value.getTreatmentService().getName(), value.isEnabled(), value.getAvailabilityMode(), windows, dates);
    }

    private static ServiceWeeklyWindow serviceWeeklyWindow(RecurringServiceAvailability value) {
        return new ServiceWeeklyWindow(value.getId(), value.getWeekday().getValue(), value.getWeekOfMonth(),
                value.getStartTime(), value.getEndTime(), value.getEffectiveFrom(),
                value.getEffectiveUntil(), value.isPublished());
    }

    private static ServiceDatedWindow datedWindow(ServiceAvailability value) {
        return new ServiceDatedWindow(value.getId(), value.getStartsAt(), value.getEndsAt(),
                value.isPublished());
    }

    private static WeeklySlot weeklySlot(ProfessionalAvailability value) {
        return new WeeklySlot(value.getId(), value.getWeekday().getValue(), value.getStartTime(),
                value.getEndTime(), value.getEffectiveFrom(), value.getEffectiveUntil(), value.isEnabled());
    }
}
