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
        assertThat(times).contains(date.atTime(11, 15));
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
}
