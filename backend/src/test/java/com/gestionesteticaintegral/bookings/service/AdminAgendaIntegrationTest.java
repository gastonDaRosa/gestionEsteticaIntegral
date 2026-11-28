package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.AdminAgendaUpdate;

import com.gestionesteticaintegral.domain.AgendaConfiguration;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.repository.AgendaRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.AgendaDefinition.Restriction;
import com.gestionesteticaintegral.domain.AgendaDefinition.RestrictionType;
import com.gestionesteticaintegral.domain.AgendaDefinition.WeeklySlot;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalAvailability;
import com.gestionesteticaintegral.domain.ProfessionalBlock;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.RecurringServiceAvailability;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.ServiceAvailability;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminAgendaIntegrationTest {
    private static final String URL = "/api/v1/admin/agenda";
    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper mapper;
    @Autowired
    UserRepository users;
    @Autowired
    TreatmentServiceRepository treatments;
    @Autowired
    AgendaService agenda;
    @Autowired
    JwtService jwt;
    @Autowired
    EntityManager entities;
    @MockitoSpyBean
    AgendaRepository configurations;
    @MockitoBean(name = "googleIdTokenDecoder")
    JwtDecoder googleDecoder;
    private User admin;
    private String token;

    @BeforeEach
    void authenticate() {
        admin = users.saveAndFlush(User.createAdministrativeUser("agenda-admin@example.test", null, Role.ADMIN));
        token = jwt.generateToken(admin);
    }

    private AgendaDefinition hours() {
        return new AgendaDefinition(java.util.stream.IntStream.rangeClosed(1, 7)
                .mapToObj(day -> new WeeklySlot(day, LocalTime.of(9, 0), LocalTime.of(18, 0))).toList(), List.of(), 1);
    }

    private String request(long version, AgendaDefinition definition) throws Exception {
        return mapper.writeValueAsString(new AdminAgendaUpdate(version, definition));
    }

    private long save(long version, AgendaDefinition definition) throws Exception {
        var response = mvc.perform(put(URL).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(request(version, definition)))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(response.getResponse().getContentAsString()).get("version").asLong();
    }

    private Restriction block(LocalDate date) {
        return new Restriction(UUID.randomUUID(), date, date, null, null, RestrictionType.BLOCK, Set.of());
    }

    @Test
    void savesReadsAndModifiesConfigurationAndRestrictions() throws Exception {
        mvc.perform(get(URL).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("version").value(-1));
        var date = LocalDate.of(2035, 6, 8);
        var original = new AgendaDefinition(hours().weeklySlots(), List.of(block(date)), 1);
        long version = save(-1, original);
        entities.clear();
        assertThat(agenda.get().definition()).isEqualTo(original);
        var restriction = original.restrictions().getFirst();
        var changed = new Restriction(restriction.id(), date.plusDays(1), date.plusDays(1),
                LocalTime.NOON, LocalTime.of(14, 0), RestrictionType.BLOCK, Set.of());
        long nextVersion = save(version, new AgendaDefinition(hours().weeklySlots(), List.of(changed), 2));
        entities.clear();
        assertThat(nextVersion).isGreaterThan(version);
        mvc.perform(get(URL).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("definition.minimumAdvanceDays").value(2))
                .andExpect(jsonPath("definition.restrictions[0].startDate").value("2035-06-09"));
    }

    @Test
    void refusesStaleEditsWithoutOverwriting() throws Exception {
        var version = save(-1, hours());
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, AgendaDefinition.empty(1))))
                .andExpect(status().isConflict()).andExpect(jsonPath("code").value("AGENDA_CHANGED"));
        assertThat(agenda.get().version()).isEqualTo(version);
        assertThat(agenda.get().definition()).isEqualTo(hours());
    }

    @Test
    void rejectsInvalidFieldsAndOverlapsWithoutPersisting() throws Exception {
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(
                        "{\"version\":-1,\"definition\":{\"weeklySlots\":null,\"restrictions\":[],\"minimumAdvanceDays\":0}}"))
                .andExpect(status().isBadRequest());
        var slots = List.of(new WeeklySlot(1, LocalTime.of(9, 0), LocalTime.NOON),
                new WeeklySlot(1, LocalTime.of(11, 0), LocalTime.of(14, 0)));
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, new AgendaDefinition(slots, List.of(), 1))))
                .andExpect(status().isUnprocessableEntity());
        assertThat(configurations.count()).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = { "CUSTOMER", "COLLABORATOR" })
    void customerAndCollaboratorWithoutPermissionMayNotWrite(Role role) throws Exception {
        var user = role == Role.CUSTOMER ? User.registerCustomer("agenda-client@example.test", null)
                : User.createAdministrativeUser("agenda-staff@example.test", null, role);
        users.saveAndFlush(user);
        var bearer = "Bearer " + jwt.generateToken(user);
        mvc.perform(get(URL).header("Authorization", bearer))
                .andExpect(role == Role.COLLABORATOR ? status().isOk() : status().isForbidden());
        mvc.perform(put(URL).header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, hours()))).andExpect(status().isForbidden());
    }

    @Test
    void collaboratorWithAgendaPermissionMayUpdateCentreHours() throws Exception {
        var collaborator = User.createAdministrativeUser("agenda-authorized@example.test", null, Role.COLLABORATOR);
        collaborator.setPermissions(Set.of(User.Permission.MANAGE_AGENDA));
        users.saveAndFlush(collaborator);
        var bearer = "Bearer " + jwt.generateToken(collaborator);
        mvc.perform(put(URL).header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, hours()))).andExpect(status().isOk());
        assertThat(agenda.get().definition()).isEqualTo(hours());
    }

    @Test
    void rejectsAnonymousInvalidTokensAndRevokedPermissions() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(request(-1, hours())))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(URL).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        admin.changeStatus(UserStatus.DISABLED);
        users.flush();
        mvc.perform(get(URL).header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyPublishedExistingServicesMayBeSelected() throws Exception {
        var service = treatments.saveAndFlush(DomainFixtures.treatment());
        var restriction = new Restriction(UUID.randomUUID(), LocalDate.of(2035, 6, 8), LocalDate.of(2035, 6, 8),
                null, null, RestrictionType.ALLOW_SERVICES, Set.of(service.getId()));
        var definition = new AgendaDefinition(hours().weeklySlots(), List.of(restriction), 1);
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, definition))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("code").value("UNAVAILABLE_SERVICES"));
        service.publish();
        treatments.flush();
        save(-1, definition);
        entities.clear();
        assertThat(agenda.get().definition()).isEqualTo(definition);
    }

    private Booking persistBooking() {
        var user = DomainFixtures.customer();
        entities.persist(user);
        var client = DomainFixtures.client(user);
        entities.persist(client);
        var professional = DomainFixtures.professional();
        entities.persist(professional.getUser());
        entities.persist(professional);
        var service = DomainFixtures.treatment();
        service.publish();
        entities.persist(service);
        var offering = new ProfessionalService(professional, service, AvailabilityMode.GENERAL);
        entities.persist(offering);
        var start = LocalDateTime.of(2035, 6, 8, 10, 0);
        var booking = Booking.requestWithVoucher(client, offering, start, start.plusHours(1),
                service.getCurrentPrice());
        entities.persist(booking);
        entities.flush();
        return booking;
    }

    @Test
    void staffAgendaShowsAvailabilityAndBlocksAfterHoldExpiresWithoutUpdatingBooking() throws Exception {
        var cancelled = persistBooking();
        var offering = cancelled.getProfessionalService();
        var date = cancelled.getStartsAt().toLocalDate();
        var start = cancelled.getStartsAt();
        cancelled.cancelByBusiness(start.minusDays(2), "Cancelación de prueba");
        save(-1, hours());
        entities.persist(new ProfessionalAvailability(offering.getProfessional(), date.getDayOfWeek(),
                LocalTime.of(9, 0), LocalTime.of(18, 0), date, date));
        entities.persist(new ProfessionalBlock(offering.getProfessional(), start.plusHours(3),
                start.plusHours(4), "Bloqueo de prueba"));
        var heldUntil = LocalDateTime.now().minusDays(1);
        var expired = Booking.requestWithPayment(cancelled.getClient(), offering, start.plusHours(1),
                start.plusHours(2), heldUntil, cancelled.getAgreedPrice(), cancelled.getAgreedDeposit(),
                PaymentMethod.CASH, UUID.randomUUID(), "prueba", heldUntil.minusHours(1));
        entities.persist(expired);
        entities.flush();
        String path = "/api/v1/staff/bookings/agenda";
        String collaboratorToken = jwt.generateToken(offering.getProfessional().getUser());

        mvc.perform(get(path).header("Authorization", "Bearer " + collaboratorToken)
                .param("from", date.toString()).param("through", date.toString())
                .param("serviceId", offering.getTreatmentService().getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookings").isEmpty())
                .andExpect(jsonPath("$.slots[?(@.type == 'AVAILABLE')]").isNotEmpty())
                .andExpect(jsonPath("$.slots[?(@.type == 'BLOCKED' && @.description == 'Bloqueo de prueba')]").isNotEmpty());

        mvc.perform(get(path).header("Authorization", "Bearer " + collaboratorToken)
                .param("from", date.toString()).param("through", date.toString())
                .param("history", "true").param("status", "EXPIRED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookings.length()").value(1))
                .andExpect(jsonPath("$.bookings[0].status").value("EXPIRED"));
        assertThat(expired.getStatus()).isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);

        mvc.perform(get(path).header("Authorization", "Bearer " + token)
                .param("from", date.toString()).param("through", date.toString())
                .param("history", "true").param("status", "CANCELLED_BY_BUSINESS"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bookings.length()").value(1))
                .andExpect(jsonPath("$.bookings[0].booking.bookingId").value(cancelled.getId().toString()));

        String detailPath = "/api/v1/staff/bookings/" + expired.getId() + "/agenda-detail";
        mvc.perform(get(detailPath).header("Authorization", "Bearer " + collaboratorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.entry.status").value("EXPIRED"))
                .andExpect(jsonPath("$.canCancel").value(false)).andExpect(jsonPath("$.canResolvePending").value(false));
        String customerToken = jwt.generateToken(cancelled.getClient().getUser());
        mvc.perform(get(detailPath).header("Authorization", "Bearer " + customerToken)).andExpect(status().isForbidden());

        var otherUser = users.saveAndFlush(User.createAdministrativeUser("other-agenda@example.test", null, Role.COLLABORATOR));
        entities.persist(new Professional(otherUser, "Otra profesional"));
        entities.flush();
        String otherToken = jwt.generateToken(otherUser);
        mvc.perform(get(detailPath).header("Authorization", "Bearer " + otherToken)).andExpect(status().isNotFound());
        mvc.perform(get(path).header("Authorization", "Bearer " + otherToken)
                .param("from", date.toString()).param("through", date.toString())
                .param("professionalId", offering.getProfessional().getId().toString())).andExpect(status().isNotFound());

        mvc.perform(get(path).header("Authorization", "Bearer " + token)
                .param("from", date.toString()).param("through", date.minusDays(1).toString()))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("INVALID_AGENDA_PERIOD"));
    }

    @Test
    void protectsExistingBookingsFromBlocksServiceRestrictionsAndClosingHours() throws Exception {
        long version = save(-1, hours());
        var booking = persistBooking();
        var date = booking.getStartsAt().toLocalDate();
        var otherService = DomainFixtures.treatment();
        otherService.publish();
        treatments.saveAndFlush(otherService);
        var allowed = new Restriction(UUID.randomUUID(), date, date, null, null, RestrictionType.ALLOW_SERVICES,
                Set.of(otherService.getId()));
        for (var definition : List.of(AgendaDefinition.empty(1),
                new AgendaDefinition(hours().weeklySlots(), List.of(block(date)), 1),
                new AgendaDefinition(hours().weeklySlots(), List.of(allowed), 1))) {
            mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                    .content(request(version, definition))).andExpect(status().isConflict())
                    .andExpect(jsonPath("code").value("EXISTING_BOOKINGS"));
        }
        entities.clear();
        assertThat(entities.find(Booking.class, booking.getId()).getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(agenda.get().definition()).isEqualTo(hours());
    }

    @Test
    void availabilityChecksPublicationDurationRestrictionsAndOccupiedSlots() throws Exception {
        save(-1, hours());
        var booking = persistBooking();
        var offering = booking.getProfessionalService();
        var id = offering.getId();
        var start = booking.getStartsAt();
        entities.persist(new ProfessionalAvailability(offering.getProfessional(), start.getDayOfWeek(),
                LocalTime.of(9, 0), LocalTime.of(18, 0), start.toLocalDate(), start.toLocalDate()));
        entities.flush();
        assertThat(agenda.isAvailable(id, start, start.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(id, start.plusHours(1), start.plusHours(2))).isTrue();
        assertThat(agenda.isAvailable(id, start.plusHours(1), start.plusHours(3))).isFalse();
        assertThatCode(() -> agenda.requireAvailableForBooking(id, start.plusHours(1), start.plusHours(2)))
                .doesNotThrowAnyException();
        var version = agenda.get().version();
        save(version, new AgendaDefinition(hours().weeklySlots(), List.of(block(start.plusDays(1).toLocalDate())), 1));
        assertThat(agenda.isAvailable(id, start.plusDays(1), start.plusDays(1).plusHours(1))).isFalse();
        booking.getProfessionalService().getTreatmentService().deactivate();
        treatments.flush();
        assertThat(agenda.isAvailable(id, start.plusHours(1), start.plusHours(2))).isFalse();
    }

    @Test
    void anExistingBookingOnlyOccupiesItsProfessional() throws Exception {
        save(-1, hours());
        var booking = persistBooking();
        var start = booking.getStartsAt();
        var first = booking.getProfessionalService();
        entities.persist(new ProfessionalAvailability(first.getProfessional(), start.getDayOfWeek(),
                LocalTime.of(9, 0), LocalTime.of(18, 0), start.toLocalDate(), start.toLocalDate()));

        var otherUser = User.createAdministrativeUser("second-professional@example.test", null, Role.COLLABORATOR);
        entities.persist(otherUser);
        var otherProfessional = new Professional(otherUser, "Otra profesional");
        entities.persist(otherProfessional);
        var second = new ProfessionalService(otherProfessional, first.getTreatmentService(), AvailabilityMode.GENERAL);
        entities.persist(second);
        var anotherTreatment = new TreatmentService("Otro tratamiento", 60,
                first.getTreatmentService().getCurrentPrice(), first.getTreatmentService().getCurrentDeposit());
        anotherTreatment.publish();
        entities.persist(anotherTreatment);
        var sameProfessionalOtherService = new ProfessionalService(first.getProfessional(),
                anotherTreatment, AvailabilityMode.GENERAL);
        entities.persist(sameProfessionalOtherService);
        entities.persist(new ProfessionalAvailability(otherProfessional, start.getDayOfWeek(),
                LocalTime.of(9, 0), LocalTime.of(18, 0), start.toLocalDate(), start.toLocalDate()));
        entities.flush();

        assertThat(agenda.isAvailable(first.getId(), start, start.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(sameProfessionalOtherService.getId(), start, start.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(second.getId(), start, start.plusHours(1))).isTrue();
        assertThatCode(() -> agenda.requireAvailableForBooking(second.getId(), start, start.plusHours(1)))
                .doesNotThrowAnyException();
    }

    @Test
    void professionalBlockDoesNotCloseOtherProfessionals() throws Exception {
        save(-1, hours());
        var date = LocalDate.of(2035, 6, 8);
        var service = DomainFixtures.treatment();
        service.publish();
        entities.persist(service);
        var firstUser = User.createAdministrativeUser("blocked-professional@example.test", null, Role.COLLABORATOR);
        var secondUser = User.createAdministrativeUser("working-professional@example.test", null, Role.COLLABORATOR);
        entities.persist(firstUser);
        entities.persist(secondUser);
        var firstProfessional = new Professional(firstUser, "Bloqueada");
        var secondProfessional = new Professional(secondUser, "Disponible");
        entities.persist(firstProfessional);
        entities.persist(secondProfessional);
        var first = new ProfessionalService(firstProfessional, service, AvailabilityMode.GENERAL);
        var second = new ProfessionalService(secondProfessional, service, AvailabilityMode.GENERAL);
        entities.persist(first);
        entities.persist(second);
        for (var professional : List.of(firstProfessional, secondProfessional))
            entities.persist(new ProfessionalAvailability(professional, date.getDayOfWeek(),
                    LocalTime.of(9, 0), LocalTime.of(18, 0), date, date));
        entities.persist(new ProfessionalBlock(firstProfessional, date.atTime(10, 0),
                date.atTime(11, 0), "Emergencia"));
        entities.flush();

        var start = date.atTime(10, 0);
        assertThat(agenda.isAvailable(first.getId(), start, start.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(second.getId(), start, start.plusHours(1))).isTrue();
    }

    @Test
    void exclusiveWindowSuppressesOtherServicesOnlyForItsProfessional() throws Exception {
        save(-1, hours());
        var date = LocalDate.of(2035, 6, 8);
        var regular = DomainFixtures.treatment();
        regular.publish();
        entities.persist(regular);
        var special = new TreatmentService("Tratamiento especial", 60, regular.getCurrentPrice(),
                regular.getCurrentDeposit());
        special.publish();
        entities.persist(special);
        var firstUser = User.createAdministrativeUser("special-professional@example.test", null, Role.COLLABORATOR);
        var secondUser = User.createAdministrativeUser("regular-professional@example.test", null, Role.COLLABORATOR);
        entities.persist(firstUser);
        entities.persist(secondUser);
        var firstProfessional = new Professional(firstUser, "Tratamiento especial");
        var secondProfessional = new Professional(secondUser, "Regular");
        entities.persist(firstProfessional);
        entities.persist(secondProfessional);
        var firstRegular = new ProfessionalService(firstProfessional, regular, AvailabilityMode.GENERAL);
        var secondRegular = new ProfessionalService(secondProfessional, regular, AvailabilityMode.GENERAL);
        var specialOffering = new ProfessionalService(firstProfessional, special, AvailabilityMode.SPECIFIC_WINDOWS);
        entities.persist(firstRegular);
        entities.persist(secondRegular);
        entities.persist(specialOffering);
        for (var professional : List.of(firstProfessional, secondProfessional))
            entities.persist(new ProfessionalAvailability(professional, date.getDayOfWeek(),
                    LocalTime.of(9, 0), LocalTime.of(18, 0), date, date));
        var window = new ServiceAvailability(specialOffering, date.atTime(10, 0), date.atTime(12, 0), true);
        window.publish();
        entities.persist(window);
        entities.flush();

        var start = date.atTime(10, 0);
        assertThat(agenda.isAvailable(firstRegular.getId(), start, start.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(secondRegular.getId(), start, start.plusHours(1))).isTrue();
        assertThat(agenda.isAvailable(specialOffering.getId(), start, start.plusHours(1))).isTrue();

        window.unpublish();
        var nonExclusiveWindow = new ServiceAvailability(specialOffering,
                date.atTime(10, 0), date.atTime(12, 0), false);
        nonExclusiveWindow.publish();
        entities.persist(nonExclusiveWindow);
        entities.flush();
        assertThat(agenda.isAvailable(firstRegular.getId(), start, start.plusHours(1))).isTrue();
        assertThat(agenda.isAvailable(specialOffering.getId(), start, start.plusHours(1))).isTrue();
    }

    @Test
    void weeklyRuleAutomaticallyOffersEveryMatchingWeekWithinItsPeriod() throws Exception {
        save(-1, hours());
        var date = LocalDate.of(2035, 6, 8);
        var service = DomainFixtures.treatment();
        service.publish();
        entities.persist(service);
        var user = User.createAdministrativeUser("weekly-professional@example.test", null, Role.COLLABORATOR);
        entities.persist(user);
        var professional = new Professional(user, "Profesional semanal");
        entities.persist(professional);
        var offering = new ProfessionalService(professional, service, AvailabilityMode.SPECIFIC_WINDOWS);
        entities.persist(offering);
        var regular = new TreatmentService("Regular semanal", 60,
                service.getCurrentPrice(), service.getCurrentDeposit());
        regular.publish();
        entities.persist(regular);
        var regularOffering = new ProfessionalService(professional, regular, AvailabilityMode.GENERAL);
        entities.persist(regularOffering);
        entities.persist(new ProfessionalAvailability(professional, date.getDayOfWeek(),
                LocalTime.of(9, 0), LocalTime.of(18, 0), date, date.plusWeeks(3)));
        var weekly = new RecurringServiceAvailability(offering, date.getDayOfWeek(),
                LocalTime.of(10, 0), LocalTime.of(11, 0), date, date.plusWeeks(2), true);
        weekly.publish();
        entities.persist(weekly);
        entities.flush();

        for (int week = 0; week <= 2; week++) {
            var start = date.plusWeeks(week).atTime(10, 0);
            assertThat(agenda.isAvailable(offering.getId(), start, start.plusHours(1))).isTrue();
            assertThat(agenda.isAvailable(regularOffering.getId(), start, start.plusHours(1))).isFalse();
        }
        var afterPeriod = date.plusWeeks(3).atTime(10, 0);
        assertThat(agenda.isAvailable(offering.getId(), afterPeriod, afterPeriod.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(regularOffering.getId(), afterPeriod, afterPeriod.plusHours(1))).isTrue();
        var wrongWeekday = date.plusDays(1).atTime(10, 0);
        assertThat(agenda.isAvailable(offering.getId(), wrongWeekday, wrongWeekday.plusHours(1))).isFalse();

        var blockedStart = date.plusWeeks(1).atTime(10, 0);
        entities.persist(new ProfessionalBlock(professional, blockedStart,
                blockedStart.plusHours(1), "No disponible esa semana"));
        entities.flush();
        assertThat(agenda.isAvailable(offering.getId(), blockedStart, blockedStart.plusHours(1))).isFalse();
        var nextStart = date.plusWeeks(2).atTime(10, 0);
        assertThat(agenda.isAvailable(offering.getId(), nextStart, nextStart.plusHours(1))).isTrue();
    }

    @Test
    void aSpecialWindowOutsideRecurringHoursStillObeysCentreRestrictions() throws Exception {
        save(-1, hours());
        var date = LocalDate.of(2035, 6, 8);
        var service = DomainFixtures.treatment();
        service.publish();
        entities.persist(service);
        var user = User.createAdministrativeUser("special-professional@example.test", null, Role.COLLABORATOR);
        entities.persist(user);
        var professional = new Professional(user, "Servicio especial");
        entities.persist(professional);
        var offering = new ProfessionalService(professional, service, AvailabilityMode.SPECIFIC_WINDOWS);
        entities.persist(offering);
        var window = new ServiceAvailability(offering, date.atTime(19, 0), date.atTime(20, 0), true);
        window.publish();
        entities.persist(window);
        var nextWeek = date.plusWeeks(1);
        var secondWindow = new ServiceAvailability(offering,
                nextWeek.atTime(19, 0), nextWeek.atTime(20, 0), true);
        secondWindow.publish();
        entities.persist(secondWindow);
        entities.flush();

        var start = date.atTime(19, 0);
        var laterStart = nextWeek.atTime(19, 0);
        assertThat(agenda.isAvailable(offering.getId(), start, start.plusHours(1))).isTrue();
        assertThat(agenda.isAvailable(offering.getId(), laterStart, laterStart.plusHours(1))).isTrue();
        var customer = DomainFixtures.customer();
        entities.persist(customer);
        var client = DomainFixtures.client(customer);
        entities.persist(client);
        var booking = Booking.requestWithVoucher(client, offering, start, start.plusHours(1),
                service.getCurrentPrice());
        entities.persist(booking);
        entities.flush();
        save(agenda.get().version(), hours());
        booking.cancelByBusiness(LocalDateTime.now(), "Cancelada para cambiar el horario");
        entities.flush();
        save(agenda.get().version(), new AgendaDefinition(hours().weeklySlots(), List.of(block(date)), 1));
        assertThat(agenda.isAvailable(offering.getId(), start, start.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(offering.getId(), laterStart, laterStart.plusHours(1))).isTrue();
    }

    @Test
    void cancelledBookingsDoNotPreventClosingTheAgenda() throws Exception {
        long version = save(-1, hours());
        var booking = persistBooking();
        booking.cancelByBusiness(LocalDateTime.now(), "Cancelada para el escenario de prueba");
        entities.flush();
        save(version, AgendaDefinition.empty(1));
        entities.clear();
        assertThat(entities.find(Booking.class, booking.getId()).getStatus())
                .isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedWriteAfterSqlRollsBackWholeConfiguration(boolean existing) throws Exception {
        try {
            long version = existing ? save(-1, hours()) : -1;
            doAnswer(invocation -> {
                var configuration = invocation.getArgument(0, AgendaConfiguration.class);
                if (configuration.getVersion() == null)
                    entities.persist(configuration);
                else
                    entities.merge(configuration);
                entities.flush();
                throw new DataIntegrityViolationException("Synthetic failure after SQL");
            }).when(configurations).saveAndFlush(any(AgendaConfiguration.class));
            mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                    .content(request(version, AgendaDefinition.empty(2)))).andExpect(status().isInternalServerError());
            assertThat(agenda.get().definition()).isEqualTo(existing ? hours() : AgendaDefinition.empty(1));
            assertThat(agenda.get().version()).isEqualTo(version);
        } finally {
            configurations.deleteAll();
            users.deleteById(admin.getId());
        }
    }
}
