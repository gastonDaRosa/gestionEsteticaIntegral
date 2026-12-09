package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.domain.AgendaDefinition;

import static org.assertj.core.api.Assertions.*;
import static com.gestionesteticaintegral.domain.AgendaDefinition.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

class AgendaRulesTest {
    private final UUID service = UUID.randomUUID();
    private final LocalDate friday = LocalDate.of(2035, 6, 8);
    private AgendaDefinition definition(List<WeeklySlot> slots, Restriction... restrictions) {
        return new AgendaDefinition(slots, List.of(restrictions), 1);
    }
    private WeeklySlot slot(int day, int start, int end) {
        return new WeeklySlot(day, LocalTime.of(start, 0), LocalTime.of(end, 0));
    }
    private Restriction restriction(LocalTime start, LocalTime end, RestrictionType type, Set<UUID> services) {
        return new Restriction(UUID.randomUUID(), friday, friday.plusDays(2), start, end, type, services);
    }
    @Test void acceptsAdjacentIntervalsButRejectsOverlapAndReversedTimes() {
        assertThatCode(() -> AgendaRules.validate(definition(List.of(slot(5, 9, 12), slot(5, 12, 18)))))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> AgendaRules.validate(definition(List.of(slot(5, 9, 13), slot(5, 12, 18)))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> AgendaRules.validate(definition(List.of(slot(5, 18, 9)))))
                .isInstanceOf(BusinessRuleException.class);
    }
    @Test void checksWholeDurationAndGapsWhileAllowingAdjacentOpeningIntervals() {
        var start = friday.atTime(11, 30);
        assertThat(AgendaRules.permits(definition(List.of(slot(5, 9, 12), slot(5, 12, 18))), service, start, start.plusHours(1))).isTrue();
        assertThat(AgendaRules.permits(definition(List.of(slot(5, 9, 12), slot(5, 13, 18))), service, start, start.plusHours(2))).isFalse();
        assertThat(AgendaRules.permits(definition(List.of(slot(5, 9, 12))), service, start, start.plusHours(1))).isFalse();
        assertThat(AgendaRules.permits(AgendaDefinition.empty(1), service, start, start.plusHours(1))).isFalse();
    }
    @Test void appliesDailyRestrictionThroughoutDateRangeWithExclusiveEnd() {
        var config = definition(List.of(slot(5, 9, 18), slot(6, 9, 18)),
                restriction(LocalTime.NOON, LocalTime.of(14, 0), RestrictionType.BLOCK, Set.of()));
        assertThat(AgendaRules.permits(config, service, friday.atTime(11, 0), friday.atTime(12, 0))).isTrue();
        assertThat(AgendaRules.permits(config, service, friday.atTime(11, 30), friday.atTime(12, 30))).isFalse();
        assertThat(AgendaRules.permits(config, service, friday.plusDays(1).atTime(13, 0), friday.plusDays(1).atTime(14, 0))).isFalse();
        assertThat(AgendaRules.permits(config, service, friday.atTime(14, 0), friday.atTime(15, 0))).isTrue();
    }
    @Test void fullDayBlocksAndServiceRestrictionsApplyWithoutOpeningClosedDays() {
        var allowed = restriction(null, null, RestrictionType.ALLOW_SERVICES, Set.of(service));
        var config = definition(List.of(slot(5, 9, 18)), allowed);
        assertThat(AgendaRules.permits(config, service, friday.atTime(10, 0), friday.atTime(11, 0))).isTrue();
        assertThat(AgendaRules.permits(config, UUID.randomUUID(), friday.atTime(10, 0), friday.atTime(11, 0))).isFalse();
        assertThat(AgendaRules.permits(config, service, friday.plusDays(1).atTime(10, 0), friday.plusDays(1).atTime(11, 0))).isFalse();
        assertThat(AgendaRules.permits(definition(List.of(slot(5, 9, 18)), restriction(null, null, RestrictionType.BLOCK, Set.of())),
                service, friday.atTime(10, 0), friday.atTime(11, 0))).isFalse();
    }
    @Test void rejectsIntersectingRestrictionsButAllowsDisjointHoursOnSameDates() {
        var morning = restriction(LocalTime.of(9, 0), LocalTime.NOON, RestrictionType.BLOCK, Set.of());
        var afternoon = restriction(LocalTime.NOON, LocalTime.of(18, 0), RestrictionType.BLOCK, Set.of());
        assertThatCode(() -> AgendaRules.validate(definition(List.of(), morning, afternoon))).doesNotThrowAnyException();
        assertThatThrownBy(() -> AgendaRules.validate(definition(List.of(), morning,
                restriction(null, null, RestrictionType.BLOCK, Set.of())))).isInstanceOf(BusinessRuleException.class);
    }
    @Test void rejectsInvalidDatesPartialTimesAndEmptyAllowedServices() {
        var invalid = new Restriction(UUID.randomUUID(), friday, friday.minusDays(1), null, null, RestrictionType.BLOCK, Set.of());
        assertThatThrownBy(() -> AgendaRules.validate(definition(List.of(), invalid))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> AgendaRules.validate(definition(List.of(), restriction(LocalTime.NOON, null, RestrictionType.BLOCK, Set.of()))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> AgendaRules.validate(definition(List.of(), restriction(null, null, RestrictionType.ALLOW_SERVICES, Set.of()))))
                .isInstanceOf(BusinessRuleException.class);
    }
    @Test void bookingCutoffUsesUruguayCalendarAndIsConfigurable() {
        var zone = ZoneId.of("America/Montevideo");
        // Friday 02:59 UTC is still Thursday 23:59 in Uruguay.
        var beforeMidnight = Clock.fixed(Instant.parse("2035-06-08T02:59:59Z"), zone);
        var midnight = Clock.fixed(Instant.parse("2035-06-08T03:00:00Z"), zone);
        var config = AgendaDefinition.empty(1);
        assertThat(AgendaRules.meetsAdvance(config, friday.atTime(10, 0), beforeMidnight)).isTrue();
        assertThat(AgendaRules.meetsAdvance(config, friday.atTime(10, 0), midnight)).isFalse();
        assertThat(AgendaRules.meetsAdvance(AgendaDefinition.empty(2), friday.atTime(10, 0), beforeMidnight)).isFalse();
    }

    // Jornada Especial: viernes 8 de 14:00 a 18:00. Domingo 10 cerrado habitualmente.
    private SpecialDay jornada(LocalDate date, int start, int end) {
        return new SpecialDay(UUID.randomUUID(), date, LocalTime.of(start, 0), LocalTime.of(end, 0));
    }
    private AgendaDefinition withJornada(SpecialDay... days) {
        return new AgendaDefinition(List.of(slot(5, 9, 18)), List.of(), 1, List.of(days));
    }
    @Test void jornadaServicesOnlyFitInsideTheJornadaEvenOnClosedDays() {
        var sunday = friday.plusDays(2);
        var config = withJornada(jornada(friday, 14, 18), jornada(sunday, 10, 12));
        assertThat(AgendaRules.centrePermits(config, true, false, service, friday.atTime(14, 0), friday.atTime(14, 45))).isTrue();
        assertThat(AgendaRules.centrePermits(config, true, false, service, friday.atTime(17, 30), friday.atTime(18, 15))).isFalse();
        assertThat(AgendaRules.centrePermits(config, true, false, service, friday.atTime(10, 0), friday.atTime(10, 45))).isFalse();
        assertThat(AgendaRules.centrePermits(config, true, false, service, sunday.atTime(10, 0), sunday.atTime(10, 45))).isTrue();
        assertThat(AgendaRules.centrePermits(config, true, false, service, friday.plusDays(1).atTime(10, 0),
                friday.plusDays(1).atTime(10, 45))).isFalse();
    }
    @Test void regularServicesCannotBeBookedAnyTimeOnAJornadaDay() {
        var config = withJornada(jornada(friday, 14, 18));
        assertThat(AgendaRules.centrePermits(config, false, false, service, friday.atTime(9, 0), friday.atTime(10, 0))).isFalse();
        assertThat(AgendaRules.centrePermits(config, false, false, service, friday.plusDays(7).atTime(9, 0),
                friday.plusDays(7).atTime(10, 0))).isTrue();
    }
    @Test void validatesJornadaTimesAndOverlapsOnTheSameDay() {
        assertThatCode(() -> AgendaRules.validate(withJornada(jornada(friday, 9, 12), jornada(friday, 12, 14))))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> AgendaRules.validate(withJornada(jornada(friday, 9, 13), jornada(friday, 12, 14))))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> AgendaRules.validate(withJornada(jornada(friday, 14, 10))))
                .isInstanceOf(BusinessRuleException.class);
    }
    @Test void alignsRegularStartsOnTheHourAndJornadaStartsInBlocks() {
        var config = withJornada(jornada(friday, 14, 18));
        assertThat(AgendaRules.alignedStart(config, false, 60, friday.atTime(10, 0))).isTrue();
        assertThat(AgendaRules.alignedStart(config, false, 60, friday.atTime(10, 15))).isFalse();
        assertThat(AgendaRules.alignedStart(config, true, 45, friday.atTime(14, 45))).isTrue();
        assertThat(AgendaRules.alignedStart(config, true, 45, friday.atTime(15, 0))).isFalse();
        assertThat(AgendaRules.alignedStart(config, true, 30, friday.atTime(15, 30))).isTrue();
    }
    @Test void readsAgendasSavedBeforeJornadasExisted() throws Exception {
        var legacy = "{\"weeklySlots\":[],\"restrictions\":[],\"minimumAdvanceDays\":1}";
        var restored = new com.gestionesteticaintegral.domain.AgendaConfiguration.DefinitionConverter()
                .convertToEntityAttribute(legacy);
        assertThat(restored.specialDays()).isEmpty();
    }
}
