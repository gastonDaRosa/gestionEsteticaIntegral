package com.gestionesteticaintegral.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.catalog.agenda.AgendaDefinition;
import com.gestionesteticaintegral.catalog.agenda.AgendaService;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminProfessionalIntegrationTest {
    private static final String URL = "/api/v1/admin/professionals";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired TreatmentServiceRepository treatments;
    @Autowired AgendaService agenda;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;
    private User admin;
    private String adminToken;

    @BeforeEach
    void setup() {
        admin = users.saveAndFlush(User.createAdministrativeUser("admin@example.test", null, Role.ADMIN));
        adminToken = jwt.generateToken(admin);
    }

    @Test
    void configuredProfessionalCanReceiveABooking() throws Exception {
        var treatment = treatments.save(new TreatmentService("Facial", 60,
                new BigDecimal("1200.00"), new BigDecimal("300.00")));
        treatment.publish();
        treatments.flush();

        var eligible = mvc.perform(get(URL + "/eligible-users").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].userId").value(admin.getId().toString()))
                .andReturn();
        assertThat(eligible.getResponse().getContentAsString()).contains("admin@example.test");

        var profile = mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"userId":"%s","name":"Leniza"}
                        """.formatted(admin.getId())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Leniza"))
                .andReturn();
        var professionalId = mapper.readTree(profile.getResponse().getContentAsString()).get("id").asText();

        var assignment = mvc.perform(post(URL + "/" + professionalId + "/services")
                .header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"serviceId":"%s"}
                        """.formatted(treatment.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availabilityMode").value("GENERAL"))
                .andReturn();
        var offeringId = mapper.readTree(assignment.getResponse().getContentAsString()).get("id").asText();

        var date = LocalDate.of(2035, 6, 15);
        int weekday = date.getDayOfWeek().getValue();
        mvc.perform(post(URL + "/" + professionalId + "/weekly-slots")
                .header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"weekday":%d,"startTime":"09:00","endTime":"17:00",
                         "effectiveFrom":"2035-01-01"}
                        """.formatted(weekday)))
                .andExpect(status().isCreated());
        agenda.replace(-1, new AgendaDefinition(List.of(new AgendaDefinition.WeeklySlot(
                weekday, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of(), 1));

        var customer = users.save(User.registerCustomer("customer@example.test", null));
        entities.persist(new Client(customer, "Ana", "Prueba", RegistrationSource.WEB));
        entities.flush();
        var booking = mvc.perform(post("/api/v1/bookings")
                .header("Authorization", bearer(jwt.generateToken(customer)))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"professionalServiceId":"%s","startsAt":"2035-06-15T10:00:00",
                         "paymentMethod":"MERCADO_PAGO"}
                        """.formatted(offeringId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.professionalServiceId").value(offeringId))
                .andReturn();
        assertThat(booking.getResponse().getContentAsString()).contains("1200.00");
    }

    @Test
    void rejectsCustomersUnpublishedServicesAndOverlappingHours() throws Exception {
        var customer = users.saveAndFlush(User.registerCustomer("customer@example.test", null));
        mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"userId":"%s","name":"Cliente"}
                        """.formatted(customer.getId())))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get(URL).header("Authorization", bearer(jwt.generateToken(customer))))
                .andExpect(status().isForbidden());

        var profile = mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"userId":"%s","name":"Leniza"}
                        """.formatted(admin.getId())))
                .andExpect(status().isCreated()).andReturn();
        var id = mapper.readTree(profile.getResponse().getContentAsString()).get("id").asText();
        var unpublished = treatments.saveAndFlush(new TreatmentService("Borrador", 30,
                BigDecimal.TEN, BigDecimal.ZERO));
        mvc.perform(post(URL + "/" + id + "/services")
                .header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"serviceId":"%s"}
                        """.formatted(unpublished.getId())))
                .andExpect(status().isUnprocessableEntity());
        var slotUrl = URL + "/" + id + "/weekly-slots";
        mvc.perform(post(slotUrl).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"weekday":1,"startTime":"09:00","endTime":"12:00","effectiveFrom":"2035-01-01"}
                        """))
                .andExpect(status().isCreated());
        mvc.perform(post(slotUrl).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(""" 
                        {"weekday":1,"startTime":"11:00","endTime":"13:00","effectiveFrom":"2035-02-01"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROFESSIONAL_HOURS_OVERLAP"));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
