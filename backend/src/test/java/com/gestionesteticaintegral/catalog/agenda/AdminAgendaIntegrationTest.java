package com.gestionesteticaintegral.catalog.agenda;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.any;
import static com.gestionesteticaintegral.catalog.agenda.AgendaDefinition.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.support.fixtures.DomainFixtures;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminAgendaIntegrationTest {
    private static final String URL = "/api/v1/admin/agenda";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired TreatmentServiceRepository treatments;
    @Autowired AgendaService agenda;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    @MockitoSpyBean AgendaRepository configurations;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;
    private User admin;
    private String token;

    @BeforeEach void authenticate() {
        admin = users.saveAndFlush(User.createAdministrativeUser("agenda-admin@example.test", null, Role.ADMIN));
        token = jwt.generateToken(admin);
    }
    private AgendaDefinition hours() {
        return new AgendaDefinition(java.util.stream.IntStream.rangeClosed(1, 7)
                .mapToObj(day -> new WeeklySlot(day, LocalTime.of(9, 0), LocalTime.of(18, 0))).toList(), List.of(), 1);
    }
    private String request(long version, AgendaDefinition definition) throws Exception {
        return mapper.writeValueAsString(new AdminAgendaController.Update(version, definition));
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
    @Test void savesReadsAndModifiesConfigurationAndRestrictions() throws Exception {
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
    @Test void refusesStaleEditsWithoutOverwriting() throws Exception {
        var version = save(-1, hours());
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, AgendaDefinition.empty(1))))
                .andExpect(status().isConflict()).andExpect(jsonPath("code").value("AGENDA_CHANGED"));
        assertThat(agenda.get().version()).isEqualTo(version);
        assertThat(agenda.get().definition()).isEqualTo(hours());
    }
    @Test void rejectsInvalidFieldsAndOverlapsWithoutPersisting() throws Exception {
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":-1,\"definition\":{\"weeklySlots\":null,\"restrictions\":[],\"minimumAdvanceDays\":0}}"))
                .andExpect(status().isBadRequest());
        var slots = List.of(new WeeklySlot(1, LocalTime.of(9, 0), LocalTime.NOON),
                new WeeklySlot(1, LocalTime.of(11, 0), LocalTime.of(14, 0)));
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, new AgendaDefinition(slots, List.of(), 1))))
                .andExpect(status().isUnprocessableEntity());
        assertThat(configurations.count()).isZero();
    }
    @ParameterizedTest @EnumSource(value = Role.class, names = {"CUSTOMER", "COLLABORATOR"})
    void rejectsNonAdministratorsForReadingAndWriting(Role role) throws Exception {
        var user = role == Role.CUSTOMER ? User.registerCustomer("agenda-client@example.test", null)
                : User.createAdministrativeUser("agenda-staff@example.test", null, role);
        users.saveAndFlush(user);
        var bearer = "Bearer " + jwt.generateToken(user);
        mvc.perform(get(URL).header("Authorization", bearer)).andExpect(status().isForbidden());
        mvc.perform(put(URL).header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, hours()))).andExpect(status().isForbidden());
    }
    @Test void rejectsAnonymousInvalidTokensAndRevokedPermissions() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(request(-1, hours())))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(URL).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        admin.changeStatus(UserStatus.DISABLED); users.flush();
        mvc.perform(get(URL).header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }
    @Test void onlyPublishedExistingServicesMayBeSelected() throws Exception {
        var service = treatments.saveAndFlush(DomainFixtures.treatment());
        var restriction = new Restriction(UUID.randomUUID(), LocalDate.of(2035, 6, 8), LocalDate.of(2035, 6, 8),
                null, null, RestrictionType.ALLOW_SERVICES, Set.of(service.getId()));
        var definition = new AgendaDefinition(hours().weeklySlots(), List.of(restriction), 1);
        mvc.perform(put(URL).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(request(-1, definition))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("code").value("UNAVAILABLE_SERVICES"));
        service.publish(); treatments.flush();
        save(-1, definition);
        entities.clear();
        assertThat(agenda.get().definition()).isEqualTo(definition);
    }
    private Booking persistBooking() {
        var user = DomainFixtures.customer(); entities.persist(user);
        var client = DomainFixtures.client(user); entities.persist(client);
        var professional = DomainFixtures.professional(); entities.persist(professional.getUser()); entities.persist(professional);
        var service = DomainFixtures.treatment(); service.publish(); entities.persist(service);
        var offering = new ProfessionalService(professional, service, AvailabilityMode.GENERAL); entities.persist(offering);
        var start = LocalDateTime.of(2035, 6, 8, 10, 0);
        var booking = Booking.requestWithVoucher(client, offering, start, start.plusHours(1), service.getCurrentPrice());
        entities.persist(booking); entities.flush();
        return booking;
    }
    @Test void protectsExistingBookingsFromBlocksServiceRestrictionsAndClosingHours() throws Exception {
        long version = save(-1, hours());
        var booking = persistBooking();
        var date = booking.getStartsAt().toLocalDate();
        var otherService = DomainFixtures.treatment(); otherService.publish(); treatments.saveAndFlush(otherService);
        var allowed = new Restriction(UUID.randomUUID(), date, date, null, null, RestrictionType.ALLOW_SERVICES, Set.of(otherService.getId()));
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
    @Test void availabilityChecksPublicationDurationRestrictionsAndOccupiedSlots() throws Exception {
        save(-1, hours());
        var booking = persistBooking();
        var id = booking.getProfessionalService().getTreatmentService().getId();
        var start = booking.getStartsAt();
        assertThat(agenda.isAvailable(id, start, start.plusHours(1))).isFalse();
        assertThat(agenda.isAvailable(id, start.plusHours(1), start.plusHours(2))).isTrue();
        assertThat(agenda.isAvailable(id, start.plusHours(1), start.plusHours(3))).isFalse();
        assertThatCode(() -> agenda.requireAvailableForBooking(id, start.plusHours(1), start.plusHours(2)))
                .doesNotThrowAnyException();
        var version = agenda.get().version();
        save(version, new AgendaDefinition(hours().weeklySlots(), List.of(block(start.plusDays(1).toLocalDate())), 1));
        assertThat(agenda.isAvailable(id, start.plusDays(1), start.plusDays(1).plusHours(1))).isFalse();
        booking.getProfessionalService().getTreatmentService().deactivate(); treatments.flush();
        assertThat(agenda.isAvailable(id, start.plusHours(1), start.plusHours(2))).isFalse();
    }
    @Test void cancelledBookingsDoNotPreventClosingTheAgenda() throws Exception {
        long version = save(-1, hours());
        var booking = persistBooking();
        booking.cancelByBusiness(LocalDateTime.now(), "Cancelada para el escenario de prueba");
        entities.flush();
        save(version, AgendaDefinition.empty(1));
        entities.clear();
        assertThat(entities.find(Booking.class, booking.getId()).getStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
    }
    @ParameterizedTest @ValueSource(booleans = {true, false})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedWriteAfterSqlRollsBackWholeConfiguration(boolean existing) throws Exception {
        try {
            long version = existing ? save(-1, hours()) : -1;
            doAnswer(invocation -> {
                var configuration = invocation.getArgument(0, AgendaConfiguration.class);
                if (configuration.getVersion() == null) entities.persist(configuration);
                else entities.merge(configuration);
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
