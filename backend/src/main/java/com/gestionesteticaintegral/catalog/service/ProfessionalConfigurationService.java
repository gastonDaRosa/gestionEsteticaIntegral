package com.gestionesteticaintegral.catalog.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalAvailability;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.ProfessionalAvailabilityRepository;
import com.gestionesteticaintegral.repository.ProfessionalRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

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

    public record StaffAccount(UUID userId, String email, String phone, Role role) { }
    public record Offering(UUID id, UUID serviceId, String serviceName, boolean enabled,
            AvailabilityMode availabilityMode) { }
    public record WeeklySlot(UUID id, int weekday, LocalTime startTime, LocalTime endTime,
            LocalDate effectiveFrom, LocalDate effectiveUntil) { }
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
    public Offering assignService(UUID professionalId, UUID serviceId) {
        var professional = activeProfessional(professionalId);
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
            existing.get().enable();
            offerings.flush();
            return offering(existing.get());
        }
        return offering(offerings.saveAndFlush(
                new ProfessionalService(professional, treatment, AvailabilityMode.GENERAL)));
    }

    @Transactional
    public WeeklySlot addWeeklySlot(UUID professionalId, int weekday, LocalTime startTime,
            LocalTime endTime, LocalDate effectiveFrom, LocalDate effectiveUntil) {
        var professional = activeProfessional(professionalId);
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

    private static boolean dateRangesOverlap(LocalDate leftStart, LocalDate leftEnd,
            LocalDate rightStart, LocalDate rightEnd) {
        return (leftEnd == null || !leftEnd.isBefore(rightStart))
                && (rightEnd == null || !rightEnd.isBefore(leftStart));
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

    private ProfessionalView view(Professional professional) {
        var user = professional.getUser();
        var services = offerings.findByProfessional(professional).stream()
                .map(ProfessionalConfigurationService::offering)
                .sorted(Comparator.comparing(Offering::serviceName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        var slots = availability.findByProfessionalAndEnabledTrue(professional).stream()
                .map(ProfessionalConfigurationService::weeklySlot)
                .sorted(Comparator.comparingInt(WeeklySlot::weekday)
                        .thenComparing(WeeklySlot::startTime))
                .toList();
        return new ProfessionalView(professional.getId(), user.getId(), professional.getName(),
                user.getEmailAccess(), user.getPhone(), user.getRole(), services, slots);
    }

    private static Offering offering(ProfessionalService value) {
        return new Offering(value.getId(), value.getTreatmentService().getId(),
                value.getTreatmentService().getName(), value.isEnabled(), value.getAvailabilityMode());
    }

    private static WeeklySlot weeklySlot(ProfessionalAvailability value) {
        return new WeeklySlot(value.getId(), value.getWeekday().getValue(), value.getStartTime(),
                value.getEndTime(), value.getEffectiveFrom(), value.getEffectiveUntil());
    }
}
