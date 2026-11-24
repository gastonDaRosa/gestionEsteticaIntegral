package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.domain.AgendaDefinition;

import java.time.*;
import java.util.HashSet;
import java.util.UUID;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import static com.gestionesteticaintegral.domain.AgendaDefinition.*;

/** Pure rules shared by configuration validation and CU01/CU02 availability checks. */
public final class AgendaRules {
    private AgendaRules() { }

    public static void validate(AgendaDefinition definition) {
        var slots = definition.weeklySlots();
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            require(slot.startTime().isBefore(slot.endTime()), "El inicio de cada franja debe ser anterior al fin");
            for (int j = 0; j < i; j++) {
                var other = slots.get(j);
                require(slot.weekday() != other.weekday() || !overlaps(slot.startTime(), slot.endTime(),
                        other.startTime(), other.endTime()), "Las franjas del horario habitual no pueden superponerse");
            }
        }
        var ids = new HashSet<UUID>();
        var restrictions = definition.restrictions();
        for (int i = 0; i < restrictions.size(); i++) {
            var restriction = restrictions.get(i);
            require(ids.add(restriction.id()), "Hay identificadores de restricciones duplicados");
            require(!restriction.endDate().isBefore(restriction.startDate()), "El rango de fechas es inválido");
            require((restriction.startTime() == null) == (restriction.endTime() == null),
                    "Completá ambas horas o seleccioná el día completo");
            require(restriction.startTime() == null || restriction.startTime().isBefore(restriction.endTime()),
                    "El inicio de la restricción debe ser anterior al fin");
            require(restriction.type() == RestrictionType.BLOCK ? restriction.serviceIds().isEmpty()
                    : !restriction.serviceIds().isEmpty(), "Seleccioná servicios solo para la restricción de tratamientos");
            for (int j = 0; j < i; j++) {
                var other = restrictions.get(j);
                boolean commonDates = !restriction.endDate().isBefore(other.startDate())
                        && !other.endDate().isBefore(restriction.startDate());
                boolean commonTimes = restriction.startTime() == null || other.startTime() == null
                        || overlaps(restriction.startTime(), restriction.endTime(), other.startTime(), other.endTime());
                require(!commonDates || !commonTimes, "Las restricciones no pueden superponerse");
            }
        }
        var specialIds = new HashSet<UUID>();
        var specialDays = definition.specialDays();
        for (int i = 0; i < specialDays.size(); i++) {
            var day = specialDays.get(i);
            require(specialIds.add(day.id()), "Hay identificadores de jornadas duplicados");
            require(day.startTime().isBefore(day.endTime()), "El inicio de la jornada debe ser anterior al fin");
            for (int j = 0; j < i; j++) {
                var other = specialDays.get(j);
                require(!day.date().equals(other.date())
                        || !overlaps(day.startTime(), day.endTime(), other.startTime(), other.endTime()),
                        "Las jornadas especiales de un mismo día no pueden superponerse");
            }
        }
    }

    /**
     * Regla del centro para una reserva. Los servicios de Jornada Especial solo entran dentro de una jornada
     * (aunque el centro esté cerrado); los demás no se reservan en un día con jornada. Las restricciones
     * del centro se aplican a ambos.
     */
    public static boolean centrePermits(AgendaDefinition definition, boolean specialDayService,
            boolean specificWindows, UUID serviceId, LocalDateTime start, LocalDateTime end) {
        if (specialDayService)
            return withinSpecialDay(definition, start, end) && permitsRestrictions(definition, serviceId, start, end);
        if (validWindow(start, end) && hasSpecialDay(definition, start.toLocalDate())) return false;
        return specificWindows ? permitsRestrictions(definition, serviceId, start, end)
                : permits(definition, serviceId, start, end);
    }

    public static boolean hasSpecialDay(AgendaDefinition definition, LocalDate date) {
        return definition.specialDays().stream().anyMatch(day -> day.date().equals(date));
    }

    public static java.util.List<AgendaDefinition.SpecialDay> specialDaysOn(AgendaDefinition definition, LocalDate date) {
        return definition.specialDays().stream().filter(day -> day.date().equals(date))
                .sorted(java.util.Comparator.comparing(AgendaDefinition.SpecialDay::startTime)).toList();
    }

    private static boolean withinSpecialDay(AgendaDefinition definition, LocalDateTime start, LocalDateTime end) {
        return validWindow(start, end) && specialDaysOn(definition, start.toLocalDate()).stream()
                .anyMatch(day -> !start.toLocalTime().isBefore(day.startTime())
                        && !end.toLocalTime().isAfter(day.endTime()));
    }

    /**
     * Inicios ofrecidos a las clientas: los servicios habituales, en hora en punto; los de Jornada Especial,
     * en bloques consecutivos de su duración más la espera, contados desde el inicio de la jornada.
     */
    public static boolean alignedStart(AgendaDefinition definition, boolean specialDayService,
            int blockMinutes, LocalDateTime start) {
        if (start.getSecond() != 0 || start.getNano() != 0) return false;
        if (!specialDayService) return start.getMinute() == 0;
        return specialDaysOn(definition, start.toLocalDate()).stream().anyMatch(day -> {
            long offset = java.time.Duration.between(day.startTime(), start.toLocalTime()).toMinutes();
            return offset >= 0 && offset % blockMinutes == 0;
        });
    }

    /** General services must fit the centre's recurring opening hours and restrictions. */
    public static boolean permits(AgendaDefinition definition, UUID serviceId,
            LocalDateTime start, LocalDateTime end) {
        return validWindow(start, end)
                && withinWeeklyHours(definition, start, end)
                && permitsRestrictions(definition, serviceId, start, end);
    }

    /** Dated special-service windows may be outside recurring hours but still obey centre restrictions. */
    public static boolean permitsRestrictions(AgendaDefinition definition, UUID serviceId,
            LocalDateTime start, LocalDateTime end) {
        if (!validWindow(start, end)) return false;
        for (var restriction : definition.restrictions()) {
            var date = start.toLocalDate();
            if (date.isBefore(restriction.startDate()) || date.isAfter(restriction.endDate())) continue;
            boolean intersects = restriction.startTime() == null || overlaps(start.toLocalTime(), end.toLocalTime(),
                    restriction.startTime(), restriction.endTime());
            if (intersects && (restriction.type() == RestrictionType.BLOCK
                    || !restriction.serviceIds().contains(serviceId))) return false;
        }
        return true;
    }

    private static boolean validWindow(LocalDateTime start, LocalDateTime end) {
        return start != null && end != null && start.isBefore(end)
                && start.toLocalDate().equals(end.toLocalDate());
    }

    private static boolean withinWeeklyHours(AgendaDefinition definition,
            LocalDateTime start, LocalDateTime end) {
        // Adjacent weekly intervals form continuous opening hours.
        var intervals = definition.weeklySlots().stream()
                .filter(slot -> slot.weekday() == start.getDayOfWeek().getValue())
                .sorted(java.util.Comparator.comparing(WeeklySlot::startTime)).toList();
        LocalTime covered = start.toLocalTime();
        for (var slot : intervals) {
            if (!slot.startTime().isAfter(covered) && slot.endTime().isAfter(covered)) covered = slot.endTime();
            if (!covered.isBefore(end.toLocalTime())) break;
        }
        return !covered.isBefore(end.toLocalTime());
    }

    public static boolean meetsAdvance(AgendaDefinition definition, LocalDateTime start, Clock clock) {
        return !start.toLocalDate().isBefore(LocalDate.now(clock).plusDays(definition.minimumAdvanceDays()));
    }

    private static boolean overlaps(LocalTime start, LocalTime end, LocalTime otherStart, LocalTime otherEnd) {
        return start.isBefore(otherEnd) && otherStart.isBefore(end);
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new BusinessRuleException("INVALID_AGENDA", message);
    }
}