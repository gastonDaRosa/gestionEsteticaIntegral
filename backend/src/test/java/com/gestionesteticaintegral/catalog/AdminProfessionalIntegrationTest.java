package com.gestionesteticaintegral.catalog;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.bookings.service.AgendaService;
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
@Import(TestcontainersConfiguration.class)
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
        entities.find(com.gestionesteticaintegral.domain.PaymentSettings.class, "MAIN")
                .update(false, true, false, 12, 24);
        admin = users.saveAndFlush(User.createAdministrativeUser("admin@example.test", null, Role.ADMIN));
        adminToken = jwt.generateToken(admin);
    }

    @Test
    void configuredProfessionalCanReceiveABooking() throws Exception {
        var treatment = treatments.save(new TreatmentService("Facial", 60,
                new BigDecimal("1200.00"), BigDecimal.ZERO));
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
                .andExpect(jsonPath("$.availabilityMode").value("CENTER_HOURS"))
                .andReturn();
        var offeringId = mapper.readTree(assignment.getResponse().getContentAsString()).get("id").asText();

        var date = LocalDate.of(2035, 6, 15);
        int weekday = date.getDayOfWeek().getValue();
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
                         "paymentMethod":"CASH"}
                        """.formatted(offeringId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_CASH_APPROVAL"))
                .andExpect(jsonPath("$.professionalServiceId").value(offeringId))
                .andReturn();
        assertThat(booking.getResponse().getContentAsString()).contains("1200.00");
        mvc.perform(put(URL + "/" + professionalId + "/services/" + offeringId
                + "/availability-mode").header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"availabilityMode\":\"SPECIFIC_WINDOWS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EXISTING_BOOKINGS"));
        mvc.perform(delete(URL + "/" + professionalId + "/services/" + offeringId)
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EXISTING_BOOKINGS"));
    }

    @Test
    void serviceWithOwnWeeklyHoursCanBeBookedOutsideCentreHours() throws Exception {
        var treatment = treatments.save(new TreatmentService("Láser", 60,
                new BigDecimal("1500.00"), BigDecimal.ZERO));
        treatment.publish();
        treatments.flush();
        var profile = mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"userId":"%s","name":"Leniza"}
                        """.formatted(admin.getId())))
                .andExpect(status().isCreated()).andReturn();
        var professionalId = mapper.readTree(profile.getResponse().getContentAsString()).get("id").asText();
        var assignment = mvc.perform(post(URL + "/" + professionalId + "/services")
                .header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"serviceId":"%s","availabilityMode":"SPECIFIC_WINDOWS"}
                        """.formatted(treatment.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availabilityMode").value("SPECIFIC_WINDOWS"))
                .andReturn();
        var offeringId = mapper.readTree(assignment.getResponse().getContentAsString()).get("id").asText();
        var date = LocalDate.of(2035, 6, 15);
        int weekday = date.getDayOfWeek().getValue();
        int otherWeekday = weekday == 7 ? 1 : weekday + 1;
        agenda.replace(-1, new AgendaDefinition(List.of(new AgendaDefinition.WeeklySlot(
                otherWeekday, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of(), 1));
        var windowUrl = URL + "/" + professionalId + "/services/" + offeringId + "/weekly-windows";
        var window = """
                {"weekday":%d,"startTime":"10:00","endTime":"13:00",
                 "effectiveFrom":"2035-01-01"}
                """.formatted(weekday);
        var createdWindow = mvc.perform(post(windowUrl).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON).content(window))
                .andExpect(status().isCreated()).andReturn();
        var windowId = mapper.readTree(createdWindow.getResponse().getContentAsString()).get("id").asText();
        assertThat(agenda.isAvailable(UUID.fromString(offeringId), date.atTime(11, 0),
                date.atTime(12, 0))).isTrue();
        mvc.perform(post(windowUrl).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON).content(window))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SERVICE_HOURS_OVERLAP"));
        mvc.perform(put(URL + "/" + professionalId + "/services/" + offeringId
                + "/availability-mode").header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"availabilityMode\":\"CENTER_HOURS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeklyWindows[0].published").value(false));
        mvc.perform(put(URL + "/" + professionalId + "/services/" + offeringId
                + "/availability-mode").header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"availabilityMode\":\"SPECIFIC_WINDOWS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeklyWindows[0].published").value(false));
        mvc.perform(patch(windowUrl + "/" + windowId)
                .header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"published\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true));
        mvc.perform(delete(windowUrl + "/" + windowId)
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isNoContent());
        assertThat(agenda.isAvailable(UUID.fromString(offeringId), date.atTime(11, 0),
                date.atTime(12, 0))).isFalse();
        var datedUrl = URL + "/" + professionalId + "/services/" + offeringId + "/dated-windows";
        var dated = mvc.perform(post(datedUrl).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"startsAt":"2035-06-15T10:00","endsAt":"2035-06-15T13:00"}
                        """))
                .andExpect(status().isCreated()).andReturn();
        var datedId = mapper.readTree(dated.getResponse().getContentAsString()).get("id").asText();
        assertThat(agenda.isAvailable(UUID.fromString(offeringId), date.atTime(11, 0),
                date.atTime(12, 0))).isTrue();
        mvc.perform(delete(datedUrl + "/" + datedId)
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void monthlyWindowOffersOnlyTheChosenWeekdayOccurrence() throws Exception {
        var treatment = treatments.save(new TreatmentService("Depilación", 60,
                new BigDecimal("1500.00"), BigDecimal.ZERO));
        treatment.publish();
        treatments.flush();
        var profile = mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"%s\",\"name\":\"Leniza\"}".formatted(admin.getId())))
                .andExpect(status().isCreated()).andReturn();
        var professionalId = mapper.readTree(profile.getResponse().getContentAsString()).get("id").asText();
        var assignment = mvc.perform(post(URL + "/" + professionalId + "/services")
                .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceId\":\"%s\",\"availabilityMode\":\"SPECIFIC_WINDOWS\"}"
                        .formatted(treatment.getId())))
                .andExpect(status().isCreated()).andReturn();
        var offeringId = mapper.readTree(assignment.getResponse().getContentAsString()).get("id").asText();
        var windowUrl = URL + "/" + professionalId + "/services/" + offeringId + "/weekly-windows";
        agenda.replace(-1, new AgendaDefinition(List.of(new AgendaDefinition.WeeklySlot(
                1, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of(), 1));
        mvc.perform(post(windowUrl).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"weekday":2,"weekOfMonth":3,"startTime":"09:00","endTime":"12:00",
                         "effectiveFrom":"2035-01-01"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.weekOfMonth").value(3));
        var id = UUID.fromString(offeringId);
        assertThat(agenda.isAvailable(id, LocalDate.of(2035, 6, 19).atTime(10, 0),
                LocalDate.of(2035, 6, 19).atTime(11, 0))).isTrue();
        assertThat(agenda.isAvailable(id, LocalDate.of(2035, 6, 12).atTime(10, 0),
                LocalDate.of(2035, 6, 12).atTime(11, 0))).isFalse();
        assertThat(agenda.isAvailable(id, LocalDate.of(2035, 6, 26).atTime(10, 0),
                LocalDate.of(2035, 6, 26).atTime(11, 0))).isFalse();
        mvc.perform(post(windowUrl).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"weekday":2,"weekOfMonth":5,"startTime":"09:00","endTime":"12:00",
                         "effectiveFrom":"2035-01-01"}
                        """))
                .andExpect(status().isCreated());
        assertThat(agenda.isAvailable(id, LocalDate.of(2035, 7, 31).atTime(10, 0),
                LocalDate.of(2035, 7, 31).atTime(11, 0))).isTrue();
    }

    @Test
    void existingGeneralOfferingCanSwitchToCentreHours() throws Exception {
        var treatment = treatments.save(new TreatmentService("Facial", 60,
                new BigDecimal("1200.00"), BigDecimal.ZERO));
        treatment.publish();
        treatments.flush();
        var profile = mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"userId":"%s","name":"Leniza"}
                        """.formatted(admin.getId())))
                .andExpect(status().isCreated()).andReturn();
        var professionalId = mapper.readTree(profile.getResponse().getContentAsString()).get("id").asText();
        var assignment = mvc.perform(post(URL + "/" + professionalId + "/services")
                .header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"serviceId":"%s","availabilityMode":"GENERAL"}
                        """.formatted(treatment.getId())))
                .andExpect(status().isCreated()).andReturn();
        var offeringId = mapper.readTree(assignment.getResponse().getContentAsString()).get("id").asText();
        var date = LocalDate.of(2035, 6, 15);
        agenda.replace(-1, new AgendaDefinition(List.of(new AgendaDefinition.WeeklySlot(
                date.getDayOfWeek().getValue(), LocalTime.of(9, 0), LocalTime.of(17, 0))),
                List.of(), 1));
        var id = UUID.fromString(offeringId);
        assertThat(agenda.isAvailable(id, date.atTime(10, 0), date.atTime(11, 0))).isFalse();
        mvc.perform(put(URL + "/" + professionalId + "/services/" + offeringId
                + "/availability-mode").header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"availabilityMode\":\"CENTER_HOURS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availabilityMode").value("CENTER_HOURS"));
        assertThat(agenda.isAvailable(id, date.atTime(10, 0), date.atTime(11, 0))).isTrue();

        mvc.perform(delete(URL + "/" + professionalId + "/services/" + offeringId)
                .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        assertThat(agenda.isAvailable(id, date.atTime(10, 0), date.atTime(11, 0))).isFalse();
        mvc.perform(post(URL + "/" + professionalId + "/services")
                .header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceId\":\"%s\",\"availabilityMode\":\"CENTER_HOURS\"}"
                        .formatted(treatment.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(offeringId))
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void collaboratorCanManageOwnDatedHoursButNotAnotherProfessionalsOrCentreHours() throws Exception {
        var alice = users.saveAndFlush(User.createAdministrativeUser(
                "alice@example.test", null, Role.COLLABORATOR));
        var bob = users.saveAndFlush(User.createAdministrativeUser(
                "bob@example.test", null, Role.COLLABORATOR));
        var aliceToken = bearer(jwt.generateToken(alice));
        var bobToken = bearer(jwt.generateToken(bob));
        var treatment = treatments.save(new TreatmentService("Láser", 60,
                new BigDecimal("1500.00"), BigDecimal.ZERO));
        treatment.publish();
        treatments.flush();

        var aliceProfile = mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + alice.getId() + "\",\"name\":\"Alice\"}"))
                .andExpect(status().isCreated()).andReturn();
        var bobProfile = mvc.perform(post(URL).header("Authorization", bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + bob.getId() + "\",\"name\":\"Bob\"}"))
                .andExpect(status().isCreated()).andReturn();
        var aliceId = mapper.readTree(aliceProfile.getResponse().getContentAsString()).get("id").asText();
        var bobId = mapper.readTree(bobProfile.getResponse().getContentAsString()).get("id").asText();
        var offering = mvc.perform(post(URL + "/" + aliceId + "/services")
                .header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceId\":\"" + treatment.getId()
                        + "\",\"availabilityMode\":\"SPECIFIC_WINDOWS\"}"))
                .andExpect(status().isCreated()).andReturn();
        var offeringId = mapper.readTree(offering.getResponse().getContentAsString()).get("id").asText();
        var date = LocalDate.of(2035, 6, 25);
        var otherWeekday = date.getDayOfWeek().getValue() == 7 ? 1 : date.getDayOfWeek().getValue() + 1;
        agenda.replace(-1, new AgendaDefinition(List.of(new AgendaDefinition.WeeklySlot(
                otherWeekday, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of(), 1));

        mvc.perform(get(URL).header("Authorization", aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(aliceId))
                .andExpect(jsonPath("$[1]").doesNotExist());
        mvc.perform(get("/api/v1/admin/agenda").header("Authorization", aliceToken))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/admin/agenda").header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get(URL + "/eligible-users").header("Authorization", aliceToken))
                .andExpect(status().isForbidden());
        mvc.perform(post(URL + "/" + bobId + "/services")
                .header("Authorization", aliceToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceId\":\"" + treatment.getId() + "\"}"))
                .andExpect(status().isForbidden());

        var generalUrl = URL + "/" + aliceId + "/weekly-slots";
        var generalCreated = mvc.perform(post(generalUrl).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekday\":1,\"startTime\":\"09:00\",\"endTime\":\"13:00\","
                        + "\"effectiveFrom\":\"2035-01-01\"}"))
                .andExpect(status().isCreated()).andReturn();
        var generalId = mapper.readTree(generalCreated.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(put(generalUrl + "/" + generalId).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"weekday\":1,\"startTime\":\"10:00\",\"endTime\":\"14:00\","
                        + "\"effectiveFrom\":\"2035-01-01\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.startTime").value("10:00:00"));
        mvc.perform(patch(generalUrl + "/" + generalId).header("Authorization", bobToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(generalUrl + "/" + generalId).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(patch(generalUrl + "/" + generalId).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        mvc.perform(delete(generalUrl + "/" + generalId).header("Authorization", bobToken))
                .andExpect(status().isForbidden());
        mvc.perform(delete(generalUrl + "/" + generalId).header("Authorization", aliceToken))
                .andExpect(status().isNoContent());
        mvc.perform(get(URL).header("Authorization", aliceToken))
                .andExpect(jsonPath("$[0].weeklySlots").isEmpty());

        var dateUrl = URL + "/" + aliceId + "/services/" + offeringId + "/dated-windows";
        var created = mvc.perform(post(dateUrl).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\"2035-06-25T10:00\",\"endsAt\":\"2035-06-25T13:00\"}"))
                .andExpect(status().isCreated()).andReturn();
        var windowId = mapper.readTree(created.getResponse().getContentAsString()).get("id").asText();
        assertThat(agenda.isAvailable(UUID.fromString(offeringId), date.atTime(11, 0),
                date.atTime(12, 0))).isTrue();
        mvc.perform(put(dateUrl + "/" + windowId).header("Authorization", bobToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\"2035-06-25T11:00\",\"endsAt\":\"2035-06-25T14:00\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(dateUrl + "/" + windowId).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\"2035-06-25T11:00\",\"endsAt\":\"2035-06-25T14:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startsAt").value("2035-06-25T11:00:00"));
        mvc.perform(patch(dateUrl + "/" + windowId).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"published\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.published").value(false));
        mvc.perform(patch(dateUrl + "/" + windowId).header("Authorization", aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"published\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.published").value(true));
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
