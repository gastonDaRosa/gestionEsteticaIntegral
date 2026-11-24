package com.gestionesteticaintegral.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.bookings.service.BookingRequestService;
import com.gestionesteticaintegral.bookings.service.StaffBookingService;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.DepositType;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentConditions;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentMode;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentPurpose;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalAvailability;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.payments.dto.BankTransferSettingsDetails;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;
import com.gestionesteticaintegral.payments.service.TransferProofService;
import com.gestionesteticaintegral.payments.service.TransferReviewService;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentSettingsRepository;

import jakarta.persistence.EntityManager;

/**
 * Historial administrativo de comprobantes (bloque 3). La base es un PostgreSQL de Testcontainers; otras
 * pruebas de la clase agregan registros, así que las aserciones se limitan a los creados en cada prueba.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class TransferProofAdministrationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    @Autowired TransactionTemplate transactions;
    @Autowired Clock agendaClock;
    @Autowired AgendaService agenda;
    @Autowired BookingRequestService requests;
    @Autowired BookingRepository bookings;
    @Autowired TransferProofService transferProofs;
    @Autowired TransferReviewService transferReviews;
    @Autowired StaffBookingService staffBookings;
    @Autowired BankTransferSettingsService transferSettings;
    @Autowired PaymentSettingsRepository paymentSettings;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    @TempDir Path directory;

    record Fixture(UUID clientId, UUID professionalId, UUID offeringId, UUID treatmentId, LocalDateTime startsAt) { }

    @BeforeEach void configure() {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco de prueba", "Estética", "Cuenta corriente", "12345", "UYU", ""));
        transactions.executeWithoutResult(status ->
                paymentSettings.lockCurrent().orElseThrow().update(true, true, true, 12, 24));
    }

    @Test void adminHistoryListsEveryProofPagedFilteredAndOnlyForAdmin() throws Exception {
        var confirmed = transferBooking(LocalDateTime.of(2036, 3, 2, 10, 0));
        var rejected = transferBooking(LocalDateTime.of(2036, 3, 2, 11, 0));
        var expired = transferBooking(LocalDateTime.of(2036, 3, 2, 12, 0));
        var cancelled = transferBooking(LocalDateTime.of(2036, 3, 2, 13, 0));
        var several = transferBooking(LocalDateTime.of(2036, 3, 2, 14, 0));
        var admin = newAdmin();
        transferReviews.approve(admin, confirmed.proofId());
        transferReviews.reject(rejected.proofId(), "El monto no coincide");
        expireHold(expired.bookingId());
        transactions.executeWithoutResult(status -> {
            var booking = bookings.lockById(expired.bookingId()).orElseThrow();
            booking.expire(LocalDateTime.now(agendaClock));
            bookings.lockById(cancelled.bookingId()).orElseThrow()
                    .cancelByClient(LocalDateTime.now(agendaClock), "No puedo asistir");
        });
        var olderOfSeveral = storedProof(several.bookingId(), LocalDateTime.of(2020, 1, 1, 9, 0));
        var adminToken = tokenOf(admin);

        // Todas las páginas: sin repetidos, orden por envío descendente y totales coherentes.
        var all = allPages(adminToken, "");
        var ids = all.stream().map(item -> item.get("proofId").asText()).toList();
        assertThat(new HashSet<>(ids)).hasSameSizeAs(ids);
        assertThat(ids).contains(confirmed.proofId().toString(), rejected.proofId().toString(),
                expired.proofId().toString(), cancelled.proofId().toString(), several.proofId().toString(),
                olderOfSeveral.toString());
        var submitted = all.stream().map(item -> LocalDateTime.parse(item.get("submittedAt").asText())).toList();
        assertThat(submitted).isSortedAccordingTo(java.util.Comparator.reverseOrder());
        assertThat(allPages(adminToken, "")).extracting(item -> item.get("proofId").asText())
                .containsExactlyElementsOf(ids);

        // Estado del comprobante y de la reserva por separado, con los datos para identificar el turno.
        var expiredRow = row(all, expired.proofId());
        assertThat(expiredRow.get("reviewStatus").asText()).isEqualTo("PENDING");
        assertThat(expiredRow.get("bookingStatus").asText()).isEqualTo("EXPIRED");
        assertThat(expiredRow.get("clientName").asText()).isEqualTo("Cliente Prueba");
        assertThat(expiredRow.get("serviceName").asText()).isEqualTo("Tratamiento de prueba");
        assertThat(expiredRow.get("startsAt").asText()).isEqualTo("2036-03-02T12:00:00");
        assertThat(expiredRow.has("fileReference")).isFalse();
        assertThat(row(all, confirmed.proofId()).get("reviewStatus").asText()).isEqualTo("ACCEPTED");
        assertThat(row(all, confirmed.proofId()).get("bookingStatus").asText()).isEqualTo("CONFIRMED");
        assertThat(row(all, rejected.proofId()).get("bookingStatus").asText()).isEqualTo("CANCELLED_BY_BUSINESS");
        assertThat(row(all, cancelled.proofId()).get("bookingStatus").asText()).isEqualTo("CANCELLED_BY_CLIENT");
        assertThat(row(all, olderOfSeveral).get("bookingId").asText()).isEqualTo(several.bookingId().toString());

        // Filtros, solos y combinados.
        assertThat(allPages(adminToken, "&reviewStatus=REJECTED"))
                .allSatisfy(item -> assertThat(item.get("reviewStatus").asText()).isEqualTo("REJECTED"))
                .extracting(item -> item.get("proofId").asText())
                .contains(rejected.proofId().toString(), olderOfSeveral.toString())
                .doesNotContain(confirmed.proofId().toString(), several.proofId().toString());
        assertThat(allPages(adminToken, "&bookingStatus=EXPIRED"))
                .allSatisfy(item -> assertThat(item.get("bookingStatus").asText()).isEqualTo("EXPIRED"))
                .extracting(item -> item.get("proofId").asText()).contains(expired.proofId().toString());
        assertThat(allPages(adminToken, "&reviewStatus=PENDING&bookingStatus=PENDING_TRANSFER_VALIDATION"))
                .extracting(item -> item.get("proofId").asText())
                .contains(several.proofId().toString())
                .doesNotContain(expired.proofId().toString(), olderOfSeveral.toString());

        // Tamaño acotado y página fuera de rango sin error.
        var clamped = page(adminToken, "?page=0&size=500");
        assertThat(clamped.get("size").asInt()).isEqualTo(50);
        var beyond = page(adminToken, "?page=9999&size=2");
        assertThat(beyond.get("items")).isEmpty();
        assertThat(beyond.get("totalItems").asLong()).isEqualTo(page(adminToken, "?size=2").get("totalItems").asLong());
        mvc.perform(get("/api/v1/admin/transfers?reviewStatus=OTRO").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Solo ADMIN: ni colaboradores ni clientes reciben el listado global.
        mvc.perform(get("/api/v1/admin/transfers")).andExpect(status().isUnauthorized());
        for (var token : List.of(tokenOf(collaboratorOf(confirmed.fixture())), tokenOf(ownerOf(confirmed.fixture())))) {
            mvc.perform(get("/api/v1/admin/transfers").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        // El historial de Agenda sigue con todas las referencias de la reserva, sin paginar comprobantes.
        var agendaItem = staffBookings.history(admin, Role.ADMIN, several.fixture().professionalId()).stream()
                .filter(item -> item.bookingId().equals(several.bookingId())).findFirst().orElseThrow();
        assertThat(agendaItem.proofs()).extracting(TransferProofSummary::proofId)
                .containsExactly(olderOfSeveral, several.proofId());
    }

    // ---------------------------------------------------------------- utilidades

    record TransferBooking(Fixture fixture, UUID bookingId, UUID proofId) { }

    TransferBooking transferBooking(LocalDateTime start) {
        var fixture = fixture(start);
        var booking = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        var proof = transferProofs.upload(ownerOf(fixture), booking.bookingId(), new MockMultipartFile("file",
                "comprobante.png", "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}));
        return new TransferBooking(fixture, booking.bookingId(), proof.proofId());
    }

    List<JsonNode> allPages(String token, String filters) throws Exception {
        var items = new ArrayList<JsonNode>();
        int totalPages;
        long totalItems;
        int page = 0;
        do {
            var result = page(token, "?size=3&page=" + page + filters);
            result.get("items").forEach(items::add);
            totalPages = result.get("totalPages").asInt();
            totalItems = result.get("totalItems").asLong();
            page++;
        } while (page < totalPages);
        assertThat(items).hasSize((int) totalItems);
        return items;
    }

    JsonNode page(String token, String query) throws Exception {
        var body = mvc.perform(get("/api/v1/admin/transfers" + query).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    static JsonNode row(List<JsonNode> items, UUID proofId) {
        return items.stream().filter(item -> item.get("proofId").asText().equals(proofId.toString()))
                .findFirst().orElseThrow();
    }

    UUID storedProof(UUID bookingId, LocalDateTime submittedAt) throws java.io.IOException {
        var file = directory.resolve(UUID.randomUUID() + ".pdf");
        java.nio.file.Files.write(file, new byte[] {'%', 'P', 'D', 'F', '-', '1', '.', '7'});
        return transactions.execute(status -> {
            var booking = entities.find(Booking.class, bookingId);
            var payment = Payment.forBooking(booking, PaymentPurpose.DEPOSIT, booking.getRequestedPaymentAmount(),
                    submittedAt);
            payment.awaitTransferValidation();
            payment.reject("Comprobante ilegible");
            entities.persist(payment);
            var proof = new PaymentProof(payment, file.toString());
            proof.reject(submittedAt.plusHours(1));
            entities.persist(proof);
            entities.flush();
            return proof.getId();
        });
    }

    void expireHold(UUID bookingId) {
        transactions.executeWithoutResult(status -> ReflectionTestUtils.setField(
                bookings.lockById(bookingId).orElseThrow(), "heldUntil", LocalDateTime.now(agendaClock).minusMinutes(1)));
    }

    UUID ownerOf(Fixture fixture) {
        return transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
    }

    UUID collaboratorOf(Fixture fixture) {
        return transactions.execute(status -> entities.find(Professional.class, fixture.professionalId())
                .getUser().getId());
    }

    UUID newAdmin() {
        return transactions.execute(status -> {
            var user = User.createAdministrativeUser("proofs-admin-" + UUID.randomUUID() + "@example.test",
                    null, Role.ADMIN);
            entities.persist(user);
            entities.flush();
            return user.getId();
        });
    }

    String tokenOf(UUID userId) {
        return transactions.execute(status -> jwt.generateToken(entities.find(User.class, userId)));
    }

    Fixture fixture(LocalDateTime start) {
        return transactions.execute(status -> {
            if (agenda.get().version() < 0) {
                var hours = java.util.stream.IntStream.rangeClosed(1, 7)
                        .mapToObj(day -> new AgendaDefinition.WeeklySlot(day, LocalTime.of(9, 0), LocalTime.of(18, 0)))
                        .toList();
                agenda.replace(-1, new AgendaDefinition(hours, List.of(), 1));
            }
            var clientUser = User.registerCustomer("client-" + UUID.randomUUID() + "@example.test", null);
            entities.persist(clientUser);
            var client = new Client(clientUser, "Cliente", "Prueba", RegistrationSource.WEB);
            entities.persist(client);
            var user = User.createAdministrativeUser("professional-" + UUID.randomUUID() + "@example.test",
                    null, Role.COLLABORATOR);
            entities.persist(user);
            var professional = new Professional(user, "Profesional de prueba");
            entities.persist(professional);
            var price = new BigDecimal("1000.00");
            var deposit = new BigDecimal("200.00");
            var treatment = new TreatmentService("Tratamiento de prueba", 60, price, deposit);
            treatment.configurePaymentConditions(new PaymentConditions(PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT,
                    deposit, true, false, true, price));
            treatment.publish();
            entities.persist(treatment);
            var offering = new ProfessionalService(professional, treatment, AvailabilityMode.GENERAL);
            entities.persist(offering);
            entities.persist(new ProfessionalAvailability(professional, start.getDayOfWeek(),
                    LocalTime.of(9, 0), LocalTime.of(18, 0), start.toLocalDate(), start.toLocalDate()));
            entities.flush();
            return new Fixture(client.getId(), professional.getId(), offering.getId(), treatment.getId(), start);
        });
    }
}
