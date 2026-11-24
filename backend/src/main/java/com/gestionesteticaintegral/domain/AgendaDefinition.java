package com.gestionesteticaintegral.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/** Immutable snapshot of the centre's agenda. Dates/times use America/Montevideo. */
public record AgendaDefinition(
        @NotNull @Size(max = 100) List<@NotNull @Valid WeeklySlot> weeklySlots,
        @NotNull @Size(max = 500) List<@NotNull @Valid Restriction> restrictions,
        @NotNull @Min(1) @Max(365) Integer minimumAdvanceDays,
        @Size(max = 200) List<@NotNull @Valid SpecialDay> specialDays) {

    /** Las configuraciones guardadas antes de la Jornada Especial no traen la lista: equivale a ninguna. */
    public AgendaDefinition {
        specialDays = specialDays == null ? List.of() : List.copyOf(specialDays);
    }

    public AgendaDefinition(List<WeeklySlot> weeklySlots, List<Restriction> restrictions, Integer minimumAdvanceDays) {
        this(weeklySlots, restrictions, minimumAdvanceDays, List.of());
    }

    /**
     * Jornada Especial: ese día solo se reservan los servicios marcados como de jornada, y únicamente en
     * este horario, aunque el centro esté cerrado. Los demás servicios no se reservan en todo el día.
     */
    public record SpecialDay(@NotNull UUID id, @NotNull LocalDate date,
            @NotNull LocalTime startTime, @NotNull LocalTime endTime) { }

    public record WeeklySlot(@Min(1) @Max(7) int weekday,
            @NotNull LocalTime startTime, @NotNull LocalTime endTime) { }

    public enum RestrictionType { BLOCK, ALLOW_SERVICES }

    // null times mean a full day. Otherwise the same interval applies EACH day of the range.
    public record Restriction(@NotNull UUID id, @NotNull LocalDate startDate,
            @NotNull LocalDate endDate, LocalTime startTime, LocalTime endTime,
            @NotNull RestrictionType type, @NotNull @Size(max = 500) Set<@NotNull UUID> serviceIds) { }

    public static AgendaDefinition empty(int minimumAdvanceDays) {
        return new AgendaDefinition(List.of(), List.of(), minimumAdvanceDays, List.of());
    }
}
