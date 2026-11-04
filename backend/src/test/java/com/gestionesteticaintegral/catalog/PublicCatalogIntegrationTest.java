package com.gestionesteticaintegral.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.catalog.agenda.AgendaConfiguration;
import com.gestionesteticaintegral.catalog.agenda.AgendaDefinition;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;

import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PublicCatalogIntegrationTest {
    private static final String URL = "/api/v1/catalog/public/services";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired EntityManager entities;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    @Test void publicSlotsRespectTheProfessionalAndExistingBookings() throws Exception {
        var date = LocalDate.of(2035, 6, 8);
        entities.persist(new AgendaConfiguration(new AgendaDefinition(List.of(
                new AgendaDefinition.WeeklySlot(date.getDayOfWeek().getValue(),
                        LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of(), 1)));
        var service = new TreatmentService("Facial", 60,
                new BigDecimal("1000.00"), new BigDecimal("200.00"));
        service.publish();
        entities.persist(service);
        entities.persist(new TreatmentService("Borrador", 60,
                new BigDecimal("100.00"), BigDecimal.ZERO));

        var firstUser = User.createAdministrativeUser("first-catalog@example.test", null, Role.COLLABORATOR);
        var secondUser = User.createAdministrativeUser("second-catalog@example.test", null, Role.COLLABORATOR);
        entities.persist(firstUser);
        entities.persist(secondUser);
        var firstProfessional = new Professional(firstUser, "Ana");
        var secondProfessional = new Professional(secondUser, "Leniza");
        entities.persist(firstProfessional);
        entities.persist(secondProfessional);
        var first = new ProfessionalService(firstProfessional, service, AvailabilityMode.CENTER_HOURS);
        var second = new ProfessionalService(secondProfessional, service, AvailabilityMode.CENTER_HOURS);
        entities.persist(first);
        entities.persist(second);

        var clientUser = User.registerCustomer("public-client@example.test", null);
        entities.persist(clientUser);
        var client = new Client(clientUser, "Cliente", "Prueba", RegistrationSource.WEB);
        entities.persist(client);
        entities.persist(Booking.requestWithVoucher(client, first, date.atTime(9, 0),
                date.atTime(10, 0), service.getCurrentPrice()));
        entities.flush();

        var published = mvc.perform(get(URL)).andExpect(status().isOk()).andReturn();
        var services = mapper.readTree(published.getResponse().getContentAsString());
        assertThat(services.size()).isEqualTo(1);
        assertThat(services.get(0).get("name").asText()).isEqualTo("Facial");

        var professionals = mvc.perform(get(URL + "/" + service.getId() + "/professionals"))
                .andExpect(status().isOk()).andReturn();
        var options = mapper.readTree(professionals.getResponse().getContentAsString());
        assertThat(options.size()).isEqualTo(2);
        assertThat(options.toString()).contains(first.getId().toString(), second.getId().toString());

        var response = mvc.perform(get(URL + "/" + service.getId() + "/availability")
                .param("date", date.toString())).andExpect(status().isOk()).andReturn();
        var slots = mapper.readTree(response.getResponse().getContentAsString());
        assertThat(slots.size()).isEqualTo(5);
        var atNine = new java.util.ArrayList<String>();
        for (var slot : slots) {
            if ("2035-06-08T09:00:00".equals(slot.get("startsAt").asText()))
                atNine.add(slot.get("professionalServiceId").asText());
        }
        assertThat(atNine).containsExactly(second.getId().toString());
    }
}
