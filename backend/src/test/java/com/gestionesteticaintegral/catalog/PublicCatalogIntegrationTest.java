package com.gestionesteticaintegral.catalog;

import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;

import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.domain.AgendaDefinition;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.catalog.service.PublicCatalogService;
import com.gestionesteticaintegral.bookings.service.BookingRequestService;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.BookingRepository;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class PublicCatalogIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired EntityManager entities;
    @Autowired PublicCatalogService catalog;
    @Autowired AgendaService agenda;
    @Autowired Clock agendaClock;
    @Autowired BookingRepository bookings;
    @Autowired BookingRequestService requests;
    @Autowired com.gestionesteticaintegral.catalog.service.ServiceManagementService serviceManagement;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder decoder;
    TreatmentService treatment;
    ProfessionalService offering;
    Professional professional;
    LocalDate date;
    final String root = "/api/v1/catalog/public/services";

    @BeforeEach void setup() {
        entities.find(PaymentSettings.class, "MAIN").update(false, true, false, 12, 24);
        date = LocalDate.now(agendaClock).plusDays(10);
        var user = User.createAdministrativeUser(UUID.randomUUID() + "@example.test", null, Role.COLLABORATOR);
        entities.persist(user);
        professional = new Professional(user, "Profesional CU01");
        entities.persist(professional);
        treatment = new TreatmentService("Servicio CU01", 60, new BigDecimal("1000"), BigDecimal.ZERO);
        treatment.updatePublicDetails("Descripción vigente", "Condiciones vigentes", 15);
        treatment.publish();
        entities.persist(treatment);
        offering = new ProfessionalService(professional, treatment, AvailabilityMode.GENERAL);
        entities.persist(offering);
        entities.persist(new ProfessionalAvailability(professional, date.getDayOfWeek(),
                LocalTime.of(9, 0), LocalTime.of(13, 0), date, date));
        agenda.replace(agenda.get().version(), new AgendaDefinition(List.of(
                new AgendaDefinition.WeeklySlot(date.getDayOfWeek().getValue(),
                        LocalTime.of(9, 0), LocalTime.of(13, 0))), List.of(), 1));
        entities.flush();
    }

    @Test void publicCatalogExcludesDraftAndInactiveAndReturnsCurrentDetails() throws Exception {
        var draft = new TreatmentService("Borrador CU01", 30, BigDecimal.TEN, BigDecimal.ZERO);
        entities.persist(draft);
        var inactive = new TreatmentService("Inactivo CU01", 30, BigDecimal.TEN, BigDecimal.ZERO);
        inactive.deactivate();
        entities.persist(inactive);
        entities.flush();
        mvc.perform(get(root)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Servicio CU01')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.name == 'Borrador CU01')]").isEmpty())
                .andExpect(jsonPath("$[?(@.name == 'Inactivo CU01')]").isEmpty());
        mvc.perform(get(root + "/" + treatment.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Descripción vigente"))
                .andExpect(jsonPath("$.conditions").value("Condiciones vigentes"))
                .andExpect(jsonPath("$.currentPrice").value(1000));
        mvc.perform(get(root + "/" + draft.getId())).andExpect(status().isNotFound());
        treatment.deactivate(); entities.flush();
        mvc.perform(get(root + "/" + treatment.getId() + "/availability").param("date", date.toString()))
                .andExpect(status().isNotFound());
    }

    @Test void queryingDoesNotReserveAndOccupancyRespectsWaitInBothDirections() throws Exception {
        long before = bookings.count();
        mvc.perform(get(root + "/" + treatment.getId() + "/availability").param("date", date.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].startsAt").value(date + "T09:00:00"));
        assertThat(bookings.count()).isEqualTo(before);
        var user = User.registerCustomer(UUID.randomUUID() + "@example.test", null);
        entities.persist(user);
        var client = new Client(user, "Cliente", "CU01", RegistrationSource.WEB);
        entities.persist(client); entities.flush();
        requests.request(new BookingRequestCommand(client.getId(), offering.getId(),
                date.atTime(10, 0), PaymentMethod.CASH, UUID.randomUUID()));
        var times = catalog.availability(treatment.getId(), date).stream()
                .map(PublicCatalogService.Slot::startsAt).toList();
        assertThat(times).doesNotContain(date.atTime(9, 0), date.atTime(10, 0), date.atTime(11, 0));
        // Las clientas solo ven horas en punto: el próximo inicio libre tras 11:15 es 12:00.
        assertThat(times).contains(date.atTime(12, 0)).doesNotContain(date.atTime(11, 15));
        assertThat(times).allMatch(start -> start.getMinute() == 0);
        assertThat(agenda.isAvailable(offering.getId(), date.atTime(11, 0), date.atTime(12, 0))).isFalse();
    }

    @Test void respectsCentreBlocksAndRejectsInvalidPeriods() throws Exception {
        agenda.replace(agenda.get().version(), new AgendaDefinition(List.of(
                new AgendaDefinition.WeeklySlot(date.getDayOfWeek().getValue(), LocalTime.of(9, 0), LocalTime.of(12, 0))),
                List.of(new AgendaDefinition.Restriction(UUID.randomUUID(), date, date, null, null,
                        AgendaDefinition.RestrictionType.BLOCK, Set.of())), 1));
        assertThat(catalog.availability(treatment.getId(), date)).isEmpty();
        mvc.perform(get(root + "/" + treatment.getId() + "/availability").param("date", date.minusYears(2).toString()))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get(root + "/" + treatment.getId() + "/availability").param("date", "invalid"))
                .andExpect(status().isBadRequest());
    }

    @Test void centreHoursKeepProfessionalsIndependentAndExposeTheirOptions() throws Exception {
        offering.changeAvailabilityMode(AvailabilityMode.CENTER_HOURS);
        var otherUser = User.createAdministrativeUser(UUID.randomUUID() + "@example.test", null, Role.COLLABORATOR);
        entities.persist(otherUser);
        var otherProfessional = new Professional(otherUser, "Otro profesional");
        entities.persist(otherProfessional);
        var otherOffering = new ProfessionalService(otherProfessional, treatment, AvailabilityMode.CENTER_HOURS);
        entities.persist(otherOffering);
        entities.flush();

        mvc.perform(get(root + "/" + treatment.getId() + "/professionals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.professionalServiceId == '" + offering.getId() + "')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.professionalServiceId == '" + otherOffering.getId() + "')]").isNotEmpty());

        var customerUser = User.registerCustomer(UUID.randomUUID() + "@example.test", null);
        entities.persist(customerUser);
        var client = new Client(customerUser, "Cliente", "CU01", RegistrationSource.WEB);
        entities.persist(client);
        entities.flush();
        requests.request(new BookingRequestCommand(client.getId(), offering.getId(),
                date.atTime(9, 0), PaymentMethod.CASH, UUID.randomUUID()));

        var atNine = catalog.availability(treatment.getId(), date).stream()
                .filter(slot -> slot.startsAt().equals(date.atTime(9, 0)))
                .map(PublicCatalogService.Slot::professionalServiceId).toList();
        assertThat(atNine).containsExactly(otherOffering.getId());
    }

    /** Jornada Especial: bloques de la duración del servicio, día cerrado habilitado y servicios habituales cerrados. */
    @Test void jornadaEspecialOffersDurationBlocksAndClosesRegularServicesThatDay() {
        var special = new TreatmentService("Depilación jornada", 45, new BigDecimal("900"), BigDecimal.ZERO);
        special.setSpecialDay(true);
        special.publish();
        entities.persist(special);
        var specialOffering = new ProfessionalService(professional, special, AvailabilityMode.GENERAL);
        entities.persist(specialOffering);
        var closedDay = date.plusDays(1);
        var weekly = agenda.get().definition().weeklySlots();
        agenda.replace(agenda.get().version(), new AgendaDefinition(weekly, List.of(), 1, List.of(
                new AgendaDefinition.SpecialDay(UUID.randomUUID(), closedDay, LocalTime.of(14, 0), LocalTime.of(16, 0)),
                new AgendaDefinition.SpecialDay(UUID.randomUUID(), date, LocalTime.of(11, 0), LocalTime.of(12, 0)))));
        entities.flush();

        assertThat(catalog.availability(special.getId(), closedDay).stream().map(PublicCatalogService.Slot::startsAt))
                .containsExactly(closedDay.atTime(14, 0), closedDay.atTime(14, 45));
        assertThat(catalog.availability(special.getId(), date.plusDays(2))).isEmpty();
        // El día con jornada no se reservan servicios habituales, ni siquiera fuera del horario de la jornada.
        assertThat(catalog.availability(treatment.getId(), date)).isEmpty();

        var user = User.registerCustomer(UUID.randomUUID() + "@example.test", null);
        entities.persist(user);
        var client = new Client(user, "Cliente", "Jornada", RegistrationSource.WEB);
        entities.persist(client); entities.flush();
        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(client.getId(), specialOffering.getId(),
                closedDay.atTime(14, 15), PaymentMethod.CASH, UUID.randomUUID())))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ConflictException.class);
        requests.request(new BookingRequestCommand(client.getId(), specialOffering.getId(),
                closedDay.atTime(14, 45), PaymentMethod.CASH, UUID.randomUUID()));
        entities.flush();
        assertThat(catalog.availability(special.getId(), closedDay).stream().map(PublicCatalogService.Slot::startsAt))
                .containsExactly(closedDay.atTime(14, 0));

        // Con reservas vigentes no se quita la jornada ni se cambia el tipo de servicio.
        assertThatThrownBy(() -> agenda.replace(agenda.get().version(), new AgendaDefinition(weekly, List.of(), 1)))
                .isInstanceOfSatisfying(com.gestionesteticaintegral.shared.exception.ConflictException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("EXISTING_BOOKINGS"));
        assertThatThrownBy(() -> serviceManagement.update(special.getId(), new com.gestionesteticaintegral.catalog.dto.ServiceRequest(
                special.getName(), 45, new BigDecimal("900"), BigDecimal.ZERO, null, null, 0, false)))
                .isInstanceOfSatisfying(com.gestionesteticaintegral.shared.exception.ConflictException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("SERVICE_HAS_ACTIVE_BOOKINGS"));
    }

    @Test void customersCannotRequestAStartOffTheHour() {
        var user = User.registerCustomer(UUID.randomUUID() + "@example.test", null);
        entities.persist(user);
        var client = new Client(user, "Cliente", "Hora", RegistrationSource.WEB);
        entities.persist(client); entities.flush();
        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(client.getId(), offering.getId(),
                date.atTime(9, 30), PaymentMethod.CASH, UUID.randomUUID())))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ConflictException.class);
        assertThat(agenda.isAvailable(offering.getId(), date.atTime(9, 30), date.atTime(10, 30))).isFalse();
        assertThat(agenda.isAvailable(offering.getId(), date.atTime(9, 0), date.atTime(10, 0))).isTrue();
    }
}
