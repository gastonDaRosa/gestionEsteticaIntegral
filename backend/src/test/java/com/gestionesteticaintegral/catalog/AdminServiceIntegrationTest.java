package com.gestionesteticaintegral.catalog;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.dao.DataIntegrityViolationException;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.any;
import tools.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminServiceIntegrationTest {
    private static final String URL = "/api/v1/admin/services";
    private static final String DATA = """
            {"name":"Facial","durationMinutes":60,"currentPrice":1000.00,"currentDeposit":200.00}
            """;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @MockitoSpyBean TreatmentServiceRepository services;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    // No se utilizan cuentas ni conexiones externas de Google.
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;
    private User admin;
    private String token;

    @BeforeEach
    void authenticateAdmin() {
        admin = users.saveAndFlush(User.createAdministrativeUser("admin@example.test", null, Role.ADMIN));
        token = jwt.generateToken(admin);
    }

    @Test
    void createsReadsAndUpdatesServiceThroughTheRealApi() throws Exception {
        mvc.perform(get(URL).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        var created = mvc.perform(post(URL).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(DATA))
                .andExpect(status().isCreated()).andExpect(header().exists("Location")).andReturn();
        String id = mapper.readTree(created.getResponse().getContentAsString()).get("id").asText();
        entities.flush();
        entities.clear();
        mvc.perform(get(URL + "/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("name").value("Facial"));
        mvc.perform(put(URL + "/" + id).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(DATA.replace("Facial", "Masaje")))
                .andExpect(status().isOk()).andExpect(jsonPath("name").value("Masaje"));
        entities.flush();
        entities.clear();
        assertThat(services.findById(UUID.fromString(id)).orElseThrow().getName()).isEqualTo("Masaje");
    }

    @Test
    void returnsAlphabeticListAndAllowsRepeatedNames() throws Exception {
        services.save(new TreatmentService("Zeta", 30, BigDecimal.ZERO, BigDecimal.ZERO));
        services.save(new TreatmentService("Alfa", 30, BigDecimal.ZERO, BigDecimal.ZERO));
        services.save(new TreatmentService("Alfa", 30, BigDecimal.ZERO, BigDecimal.ZERO));
        mvc.perform(get(URL).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("length()").value(3))
                .andExpect(jsonPath("$[0].name").value("Alfa")).andExpect(jsonPath("$[2].name").value("Zeta"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "{\"name\":\" \"}",
        "{\"name\":\"Facial\",\"durationMinutes\":0,\"currentPrice\":0,\"currentDeposit\":0}",
        "{\"name\":\"Facial\",\"durationMinutes\":1.5,\"currentPrice\":0,\"currentDeposit\":0}",
        "{\"name\":\"Facial\",\"durationMinutes\":60,\"currentPrice\":-1,\"currentDeposit\":0}",
        "{\"name\":\"Facial\",\"durationMinutes\":60,\"currentPrice\":0,\"currentDeposit\":1.001}"
    })
    void rejectsInvalidRequestsWithoutSaving(String data) throws Exception {
        mvc.perform(post(URL).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(data)).andExpect(status().isBadRequest());
        assertThat(services.count()).isZero();
    }

    @Test
    void validatesDepositOnCreateAndWhenLoweringPrice() throws Exception {
        mvc.perform(post(URL).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(DATA.replace("200.00", "1000.01")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("errors.currentDeposit").value("La seña no puede superar el precio"));
        assertThat(services.count()).isZero();
        var service = services.saveAndFlush(new TreatmentService("Facial", 60, new BigDecimal("1000"), new BigDecimal("200")));
        mvc.perform(put(URL + "/" + service.getId()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(DATA.replace("1000.00", "100.00")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("errors.currentDeposit").exists());
        entities.clear();
        assertThat(services.findById(service.getId()).orElseThrow().getCurrentPrice()).isEqualByComparingTo("1000");
        mvc.perform(put(URL + "/" + service.getId()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(DATA.replace("200.00", "1000.00")))
                .andExpect(status().isOk());
    }

    @Test
    void reportsMissingServices() throws Exception {
        String missing = URL + "/" + UUID.randomUUID();
        mvc.perform(get(missing).header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
        mvc.perform(put(missing).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(DATA)).andExpect(status().isNotFound());
    }

    @Test
    void requiresAuthenticationAndRejectsTamperedToken() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(DATA)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL).header("Authorization", "Bearer invalid-token")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"CUSTOMER", "COLLABORATOR"})
    void rejectsOtherRoles(Role role) throws Exception {
        User user = role == Role.CUSTOMER ? User.registerCustomer("other@example.test", null)
                : User.createAdministrativeUser("other@example.test", null, role);
        users.saveAndFlush(user);
        String otherToken = jwt.generateToken(user);
        mvc.perform(get(URL).header("Authorization", "Bearer " + otherToken)).andExpect(status().isForbidden());
        mvc.perform(post(URL).header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON).content(DATA)).andExpect(status().isForbidden());
        mvc.perform(put(URL + "/" + UUID.randomUUID()).header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON).content(DATA)).andExpect(status().isForbidden());
        assertThat(services.count()).isZero();
    }

    @Test
    void respectsAccountBlockingAndRoleChangesAfterTokenIssuance() throws Exception {
        admin.changeStatus(UserStatus.BLOCKED);
        users.flush();
        mvc.perform(get(URL).header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        admin.changeStatus(UserStatus.ACTIVE);
        admin.changeRole(Role.COLLABORATOR);
        users.flush();
        mvc.perform(get(URL).header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
    }

    @Test
    void preservesExistingBookingPricesAndScheduleWhenCatalogChanges() throws Exception {
        var service = services.save(new TreatmentService("Facial", 60, new BigDecimal("1000"), new BigDecimal("200")));
        service.publish();
        var customer = users.save(User.registerCustomer("client@example.test", null));
        var client = new Client(customer, "Ana", "Prueba", RegistrationSource.WEB);
        entities.persist(client);
        var professional = new Professional(admin, "Profesional");
        entities.persist(professional);
        var offering = new ProfessionalService(professional, service, AvailabilityMode.GENERAL);
        entities.persist(offering);
        var starts = LocalDateTime.of(2035, 6, 10, 10, 0);
        var booking = Booking.requestWithPayment(client, offering, starts, starts.plusHours(1),
                LocalDateTime.now().plusDays(1), new BigDecimal("1000"), new BigDecimal("200"), PaymentMethod.BANK_TRANSFER);
        entities.persist(booking);
        var bookingId = booking.getId();
        mvc.perform(put(URL + "/" + service.getId()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(DATA.replace("1000.00", "1500.00").replace("60", "90")))
                .andExpect(status().isOk());
        entities.flush();
        entities.clear();
        var stored = entities.find(Booking.class, bookingId);
        assertThat(stored.getAgreedPrice()).isEqualByComparingTo("1000");
        assertThat(stored.getAgreedDeposit()).isEqualByComparingTo("200");
        assertThat(stored.getStartsAt()).isEqualTo(starts);
        assertThat(stored.getEndsAt()).isEqualTo(starts.plusHours(1));
        mvc.perform(post(URL + "/" + service.getId() + "/deactivate").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("status").value("INACTIVE"));
        entities.flush();
        entities.clear();
        stored = entities.find(Booking.class, bookingId);
        assertThat(stored.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(stored.getAgreedPrice()).isEqualByComparingTo("1000");
        assertThat(stored.getAgreedDeposit()).isEqualByComparingTo("200");
        assertThat(stored.getStartsAt()).isEqualTo(starts);
        assertThat(stored.getEndsAt()).isEqualTo(starts.plusHours(1));
        stored.confirm();
        assertThat(stored.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void publishesDeactivatesAndRepublishesWithPersistentStates() throws Exception {
        var service = services.saveAndFlush(new TreatmentService("Facial", 60, BigDecimal.TEN, BigDecimal.ONE));
        var id = service.getId();
        assertThat(service.getStatus()).isEqualTo(ServiceStatus.DRAFT);
        assertThat(services.findByStatusOrderByNameAscIdAsc(ServiceStatus.PUBLISHED)).isEmpty();
        mvc.perform(post(URL + "/" + id + "/publish").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("status").value("PUBLISHED"));
        entities.clear();
        assertThat(services.findByStatusOrderByNameAscIdAsc(ServiceStatus.PUBLISHED)).hasSize(1);
        mvc.perform(post(URL + "/" + id + "/publish").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
        mvc.perform(post(URL + "/" + id + "/deactivate").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("status").value("INACTIVE"));
        entities.clear();
        assertThat(services.findByStatusOrderByNameAscIdAsc(ServiceStatus.PUBLISHED)).isEmpty();
        mvc.perform(post(URL + "/" + id + "/deactivate").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
        mvc.perform(post(URL + "/" + id + "/publish").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("status").value("PUBLISHED"));
    }

    @Test
    void rejectsPublicationOfInvalidLegacyData() throws Exception {
        var service = services.saveAndFlush(new TreatmentService("Facial", 60, BigDecimal.TEN, BigDecimal.ONE));
        // Simula datos anteriores a la regla de seña sin pasar por la validación actual.
        entities.createNativeQuery("update services set current_deposit = 20 where id = :id")
                .setParameter("id", service.getId()).executeUpdate();
        entities.clear();
        mvc.perform(post(URL + "/" + service.getId() + "/publish").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("code").value("SERVICE_NOT_READY"));
        assertThat(services.findById(service.getId()).orElseThrow().getStatus()).isEqualTo(ServiceStatus.DRAFT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"publish", "deactivate"})
    void rejectsUnauthorizedStateChanges(String action) throws Exception {
        String path = URL + "/" + UUID.randomUUID() + "/" + action;
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
        var customer = users.saveAndFlush(User.registerCustomer("customer@example.test", null));
        mvc.perform(post(path).header("Authorization", "Bearer " + jwt.generateToken(customer)))
                .andExpect(status().isForbidden());
        mvc.perform(post(path).header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"update", "publish", "deactivate"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackChangesWhenPersistenceFails(String action) throws Exception {
        var service = new TreatmentService("Facial", 60, BigDecimal.TEN, BigDecimal.ONE);
        if (action.equals("deactivate")) service.publish();
        var originalStatus = service.getStatus();
        services.saveAndFlush(service);
        try {
            // Fuerza un fallo después de escribir SQL, para comprobar el rollback real.
            doAnswer(invocation -> {
                entities.flush();
                throw new DataIntegrityViolationException("Fallo sintético de persistencia");
            }).when(services).flush();
            var request = action.equals("update") ? put(URL + "/" + service.getId())
                    .contentType(MediaType.APPLICATION_JSON).content(DATA)
                    : post(URL + "/" + service.getId() + "/" + action);
            mvc.perform(request.header("Authorization", "Bearer " + token))
                    .andExpect(status().isInternalServerError());
            var stored = services.findById(service.getId()).orElseThrow();
            assertThat(stored.getStatus()).isEqualTo(originalStatus);
            assertThat(stored.getCurrentPrice()).isEqualByComparingTo(BigDecimal.TEN);
        } finally {
            services.deleteById(service.getId());
            users.deleteById(admin.getId());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackNewServiceWhenCreationFailsAfterWritingSql() throws Exception {
        try {
            doAnswer(invocation -> {
                entities.persist(invocation.getArgument(0, TreatmentService.class));
                entities.flush();
                throw new DataIntegrityViolationException("Fallo sintético después del alta");
            }).when(services).saveAndFlush(any(TreatmentService.class));
            mvc.perform(post(URL).header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(DATA))
                    .andExpect(status().isInternalServerError());
            assertThat(services.count()).isZero();
        } finally {
            services.deleteAll();
            users.deleteById(admin.getId());
        }
    }
}
