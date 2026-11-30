package com.gestionesteticaintegral.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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
import com.gestionesteticaintegral.bookings.event.BookingConfirmedEvent;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.DepositType;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentConditions;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentMode;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.PaymentStatus;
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
import com.gestionesteticaintegral.payments.dto.LateTransferApproval;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;
import com.gestionesteticaintegral.payments.service.LateTransferReviewService;
import com.gestionesteticaintegral.payments.service.TransferProofService;
import com.gestionesteticaintegral.payments.service.TransferReviewService;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.repository.PaymentSettingsRepository;

import jakarta.persistence.EntityManager;

/**
 * Historial administrativo de comprobantes (bloque 3). La base es un PostgreSQL de Testcontainers; otras
 * pruebas de la clase agregan registros, así que las aserciones se limitan a los creados en cada prueba.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TransferProofAdministrationIntegrationTest.ConfirmedEvents.class })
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
    @MockitoSpyBean AuditLogRepository auditLogs;
    @Autowired PaymentRepository payments;
    @Autowired LateTransferReviewService lateReviews;
    @Autowired ConfirmedEvents confirmedEvents;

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
        transferReviews.reject(admin, rejected.proofId(), "El monto no coincide");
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

    // ---------------------------------------------------------------- bloque 4: revisión tardía

    @Test void lateReviewConfirmsExpiredTransfersOnceWhenTheSlotIsStillFree() throws Exception {
        var persisted = transferBooking(LocalDateTime.of(2036, 4, 6, 10, 0));
        var logical = transferBooking(LocalDateTime.of(2036, 4, 6, 12, 0));
        persistExpired(persisted.bookingId());
        expireHold(logical.bookingId());
        var amountBefore = state(logical).paymentAmount();
        var admin = newAdmin();
        var adminToken = tokenOf(admin);

        // La aprobación ordinaria sigue rechazando la retención vencida y no cambia nada.
        assertThatThrownBy(() -> transferReviews.approve(admin, logical.proofId()))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_HOLD_EXPIRED"));
        assertThat(state(logical).bookingStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        var listed = allPages(adminToken, "&reviewStatus=PENDING");
        assertThat(row(listed, persisted.proofId()).get("lateReviewAvailable").asBoolean()).isTrue();
        assertThat(row(listed, logical.proofId()).get("lateReviewAvailable").asBoolean()).isTrue();

        for (var transfer : List.of(persisted, logical)) {
            lateApproval(adminToken, transfer.proofId()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.outcome").value("CONFIRMED"))
                    .andExpect(jsonPath("$.bookingStatus").value("CONFIRMED"));
            var after = state(transfer);
            assertThat(after.bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(after.heldUntil()).isNull();
            assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.ACCEPTED);
            assertThat(after.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
            assertThat(after.payments()).isEqualTo(1);
            assertThat(after.paymentAmount()).isEqualByComparingTo(amountBefore);
            assertThat(confirmations(transfer)).singleElement().satisfies(log -> {
                assertThat(log.getPreviousState()).isEqualTo("EXPIRED");
                assertThat(actorOf(log)).isEqualTo(admin);
            });
            assertThat(confirmedEvents.count(transfer.bookingId())).isEqualTo(1);

            // Reintento: misma respuesta, sin otra auditoría, evento ni pago.
            lateApproval(adminToken, transfer.proofId()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.outcome").value("ALREADY_CONFIRMED"));
            assertThat(confirmations(transfer)).hasSize(1);
            assertThat(confirmedEvents.count(transfer.bookingId())).isEqualTo(1);
            assertThat(state(transfer).payments()).isEqualTo(1);
        }
        // El vencimiento que el proceso automático no había registrado queda auditado con el actor.
        assertThat(audits(logical.bookingId(), "Booking:EXPIRE")).singleElement()
                .satisfies(log -> assertThat(actorOf(log)).isEqualTo(admin));
        assertThat(row(allPages(adminToken, "&reviewStatus=ACCEPTED"), persisted.proofId())
                .get("lateReviewAvailable").asBoolean()).isFalse();
    }

    @Test void lateReviewAsksForManualCoordinationWhenTheSlotPassedIsTakenOrNoLongerOffered() throws Exception {
        var passed = transferBooking(LocalDateTime.of(2036, 4, 7, 10, 0));
        var taken = transferBooking(LocalDateTime.of(2036, 4, 7, 12, 0));
        var notOffered = transferBooking(LocalDateTime.of(2036, 4, 7, 14, 0));
        for (var transfer : List.of(passed, taken, notOffered)) persistExpired(transfer.bookingId());
        transactions.executeWithoutResult(status -> {
            var booking = bookings.lockById(passed.bookingId()).orElseThrow();
            var start = LocalDateTime.now(agendaClock).minusHours(2);
            ReflectionTestUtils.setField(booking, "startsAt", start);
            ReflectionTestUtils.setField(booking, "endsAt", start.plusHours(1));
            entities.find(ProfessionalService.class, notOffered.fixture().offeringId()).disable();
        });
        // Otra clienta toma el horario liberado por el vencimiento.
        var other = requests.request(new BookingRequestCommand(newClient(), taken.fixture().offeringId(),
                taken.fixture().startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        var adminToken = tokenOf(newAdmin());

        lateApproval(adminToken, passed.proofId()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LATE_TRANSFER_SLOT_PASSED"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("coordiná manualmente")));
        for (var transfer : List.of(taken, notOffered)) {
            lateApproval(adminToken, transfer.proofId()).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("LATE_TRANSFER_SLOT_UNAVAILABLE"));
        }
        for (var transfer : List.of(passed, taken, notOffered)) assertUnchangedExpired(transfer);
        assertThat(bookings.findById(other.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test void lateReviewDoesNotReopenReviewedOrCancelledTransfersAndIsOnlyForAdmin() throws Exception {
        var rejected = transferBooking(LocalDateTime.of(2036, 4, 8, 10, 0));
        var cancelled = transferBooking(LocalDateTime.of(2036, 4, 8, 12, 0));
        var inTime = transferBooking(LocalDateTime.of(2036, 4, 8, 14, 0));
        var expired = transferBooking(LocalDateTime.of(2036, 4, 8, 16, 0));
        transferReviews.reject(newAdmin(), rejected.proofId(), "El monto no coincide");
        transactions.executeWithoutResult(status -> bookings.lockById(cancelled.bookingId()).orElseThrow()
                .cancelByClient(LocalDateTime.now(agendaClock), "No puedo asistir"));
        persistExpired(expired.bookingId());
        var adminToken = tokenOf(newAdmin());

        lateApproval(adminToken, rejected.proofId()).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRANSFER_ALREADY_REVIEWED"));
        lateApproval(adminToken, cancelled.proofId()).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("LATE_TRANSFER_NOT_ALLOWED"));
        lateApproval(adminToken, inTime.proofId()).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_EXPIRED"));
        lateApproval(adminToken, UUID.randomUUID()).andExpect(status().isNotFound());
        assertThat(state(rejected).bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(state(rejected).reviewStatus()).isEqualTo(PaymentProofStatus.REJECTED);
        assertThat(state(cancelled).bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(state(inTime).bookingStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);

        mvc.perform(post("/api/v1/admin/transfers/" + expired.proofId() + "/late-approval"))
                .andExpect(status().isUnauthorized());
        for (var token : List.of(tokenOf(collaboratorOf(expired.fixture())), tokenOf(ownerOf(expired.fixture())))) {
            lateApproval(token, expired.proofId()).andExpect(status().isForbidden());
        }
        assertUnchangedExpired(expired);
    }

    @Test void lateReviewRollsBackEveryChangeWhenAPartFails() throws Exception {
        var transfer = transferBooking(LocalDateTime.of(2036, 4, 9, 10, 0));
        expireHold(transfer.bookingId());
        var admin = newAdmin();
        doThrow(new IllegalStateException("Falla simulada al auditar")).when(auditLogs).save(
                argThat((AuditLog log) -> log != null && "CONFIRMED:LATE_VALIDATED_TRANSFER".equals(log.getNewState())));
        try {
            assertThatThrownBy(() -> lateReviews.approve(admin, transfer.proofId()))
                    .hasMessage("Falla simulada al auditar");
        } finally {
            reset(auditLogs);
        }
        // Ni el vencimiento registrado en la misma operación ni la confirmación quedaron guardados.
        var after = state(transfer);
        assertThat(after.bookingStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.PENDING);
        assertThat(after.paymentStatus()).isEqualTo(PaymentStatus.PENDING_VALIDATION);
        assertThat(auditLogs.findByEntityId(transfer.bookingId())).noneMatch(log ->
                log.getEntity().equals("Booking:EXPIRE") || log.getEntity().equals("Booking:CONFIRM"));
        assertThat(confirmedEvents.count(transfer.bookingId())).isZero();

        assertThat(lateReviews.approve(admin, transfer.proofId()).outcome())
                .isEqualTo(LateTransferApproval.Outcome.CONFIRMED);
    }

    @Test void lateReviewAndANewBookingOfTheSameSlotNeverBothKeepIt() throws Exception {
        var admin = newAdmin();
        for (int attempt = 0; attempt < 3; attempt++) {
            var transfer = transferBooking(LocalDateTime.of(2036, 4, 10, 9 + 2 * attempt, 0));
            persistExpired(transfer.bookingId());
            var client = newClient();
            var results = race(
                    () -> lateReviews.approve(admin, transfer.proofId()),
                    () -> requests.request(new BookingRequestCommand(client, transfer.fixture().offeringId(),
                            transfer.fixture().startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null)));
            assertThat(results.stream().filter(result -> !(result instanceof Throwable))).hasSize(1);
            assertThat(results).filteredOn(result -> result instanceof Throwable)
                    .singleElement().isInstanceOf(ConflictException.class);
            assertThat(activeBookingsAt(transfer)).isEqualTo(1);
        }
    }

    @Test void concurrentReviewsOfTheSameTransferConfirmItOnceAndDoNotDeadlock() throws Exception {
        var admin = newAdmin();
        var twice = transferBooking(LocalDateTime.of(2036, 4, 11, 10, 0));
        persistExpired(twice.bookingId());
        var outcomes = race(() -> lateReviews.approve(admin, twice.proofId()).outcome(),
                () -> lateReviews.approve(admin, twice.proofId()).outcome());
        assertThat(outcomes).containsExactlyInAnyOrder(LateTransferApproval.Outcome.CONFIRMED,
                LateTransferApproval.Outcome.ALREADY_CONFIRMED);
        assertThat(confirmations(twice)).hasSize(1);
        assertThat(confirmedEvents.count(twice.bookingId())).isEqualTo(1);

        // Revisión ordinaria y tardía a la vez sobre un plazo vencido: terminan las dos y confirma una sola.
        var mixed = transferBooking(LocalDateTime.of(2036, 4, 11, 12, 0));
        expireHold(mixed.bookingId());
        var results = race(() -> lateReviews.approve(admin, mixed.proofId()).outcome(),
                () -> { transferReviews.approve(admin, mixed.proofId()); return "ordinaria"; });
        assertThat(results).contains(LateTransferApproval.Outcome.CONFIRMED);
        assertThat(results).filteredOn(result -> result instanceof BusinessRuleException).singleElement()
                .satisfies(error -> assertThat(((BusinessRuleException) error).getCode())
                        .isIn("BOOKING_HOLD_EXPIRED", "TRANSFER_NOT_PENDING"));
        assertThat(state(mixed).bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(confirmedEvents.count(mixed.bookingId())).isEqualTo(1);
    }

    @Test void adminHistoryShowsWhoRejectedEachProofAndWhy() throws Exception {
        var first = transferBooking(LocalDateTime.of(2036, 5, 5, 10, 0));
        var second = transferBooking(LocalDateTime.of(2036, 5, 5, 12, 0));
        var accepted = transferBooking(LocalDateTime.of(2036, 5, 5, 14, 0));
        var pending = transferBooking(LocalDateTime.of(2036, 5, 5, 16, 0));
        var byClientName = transferBooking(LocalDateTime.of(2036, 5, 6, 10, 0));
        var nameless = transferBooking(LocalDateTime.of(2036, 5, 6, 12, 0));
        var ana = newAdmin("Ana Administradora");
        // Sin nombre visible: se usa el de su ficha de clienta, como en Usuarios. Sin ninguno, nunca el correo.
        var withClient = newAdmin(null);
        transactions.executeWithoutResult(status -> entities.persist(new Client(entities.find(User.class, withClient),
                "Carla", "Pérez", RegistrationSource.WEB)));
        var withoutName = newAdmin(null);
        var bea = newAdmin("Bea Revisora");
        var special = "No llegó <b>la</b> transferencia & \"más\"";
        transferReviews.reject(ana, first.proofId(), "El monto no coincide");
        transferReviews.reject(bea, second.proofId(), special);
        transferReviews.approve(ana, accepted.proofId());
        transferReviews.reject(withClient, byClientName.proofId(), "No se lee el comprobante");
        transferReviews.reject(withoutName, nameless.proofId(), "No llegó la transferencia");
        // Comprobante anterior de la misma reserva, rechazado antes de que existiera la auditoría del responsable.
        var historic = storedProof(first.bookingId(), LocalDateTime.of(2026, 1, 3, 9, 0));
        var adminToken = tokenOf(newAdmin());

        org.mockito.Mockito.clearInvocations(auditLogs);
        var items = allPages(adminToken, "&reviewStatus=REJECTED");
        // Una consulta de auditorías por página (size=3), no una por tarjeta.
        org.mockito.Mockito.verify(auditLogs, org.mockito.Mockito.atMost((items.size() + 2) / 3))
                .findByEntityAndEntityIdInOrderByOccurredAtDescIdDesc(org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyCollection());
        assertThat(row(items, first.proofId()).get("rejectedBy").asText()).isEqualTo("Ana Administradora");
        assertThat(row(items, first.proofId()).get("rejectionReason").asText()).isEqualTo("El monto no coincide");
        assertThat(row(items, second.proofId()).get("rejectedBy").asText()).isEqualTo("Bea Revisora");
        assertThat(row(items, second.proofId()).get("rejectionReason").asText()).isEqualTo(special);
        // El histórico comparte reserva con el primero: no hereda su responsable ni el motivo de la cancelación.
        assertThat(row(items, historic).get("rejectedBy").isNull()).isTrue();
        assertThat(row(items, historic).get("rejectionReason").asText()).isEqualTo("Comprobante ilegible");
        assertThat(row(items, byClientName.proofId()).get("rejectedBy").asText()).isEqualTo("Carla Pérez");
        assertThat(row(items, nameless.proofId()).get("rejectedBy").isNull()).isTrue();
        assertThat(row(items, nameless.proofId()).get("rejectionReason").asText()).isEqualTo("No llegó la transferencia");

        var all = allPages(adminToken, "");
        for (var proof : List.of(accepted.proofId(), pending.proofId())) {
            assertThat(row(all, proof).get("rejectedBy").isNull()).isTrue();
            assertThat(row(all, proof).get("rejectionReason").isNull()).isTrue();
        }
        var body = mvc.perform(get("/api/v1/admin/transfers?reviewStatus=REJECTED&size=50")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("proofs-admin-").doesNotContain("fileReference").doesNotContain("previousState")
                .doesNotContain("comprobante=").doesNotContain(directory.getFileName().toString());
        for (var token : List.of(tokenOf(ownerOf(first.fixture())), tokenOf(collaboratorOf(first.fixture())))) {
            mvc.perform(get("/api/v1/admin/transfers").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }
    }

    UUID newAdmin(String displayName) {
        return transactions.execute(status -> {
            var user = User.createAdministrativeUser("proofs-admin-" + UUID.randomUUID() + "@example.test",
                    null, Role.ADMIN);
            user.setDisplayName(displayName);
            entities.persist(user);
            entities.flush();
            return user.getId();
        });
    }

    record ProofState(BookingStatus bookingStatus, LocalDateTime heldUntil, PaymentProofStatus reviewStatus,
            PaymentStatus paymentStatus, BigDecimal paymentAmount, int payments) { }

    ProofState state(TransferBooking transfer) {
        return transactions.execute(status -> {
            entities.clear();
            var booking = entities.find(Booking.class, transfer.bookingId());
            var proof = entities.find(PaymentProof.class, transfer.proofId());
            return new ProofState(booking.getStatus(), booking.getHeldUntil(), proof.getReviewStatus(),
                    proof.getPayment().getStatus(), proof.getPayment().getAmount(),
                    payments.findByBookingIdOrderByCreatedAtDesc(transfer.bookingId()).size());
        });
    }

    void assertUnchangedExpired(TransferBooking transfer) {
        var after = state(transfer);
        assertThat(after.bookingStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.PENDING);
        assertThat(after.paymentStatus()).isEqualTo(PaymentStatus.PENDING_VALIDATION);
        assertThat(after.payments()).isEqualTo(1);
        assertThat(confirmations(transfer)).isEmpty();
        assertThat(confirmedEvents.count(transfer.bookingId())).isZero();
    }

    List<AuditLog> confirmations(TransferBooking transfer) {
        return audits(transfer.bookingId(), "Booking:CONFIRM");
    }

    List<AuditLog> audits(UUID bookingId, String entity) {
        return auditLogs.findByEntityId(bookingId).stream().filter(log -> log.getEntity().equals(entity)).toList();
    }

    UUID actorOf(AuditLog log) {
        return transactions.execute(status -> entities.find(AuditLog.class, log.getId()).getActorUser().getId());
    }

    long activeBookingsAt(TransferBooking transfer) {
        return transactions.execute(status -> entities.createQuery("select count(b) from Booking b "
                        + "where b.professionalService.id = :offering and b.startsAt = :start and b.status in :active",
                        Long.class)
                .setParameter("offering", transfer.fixture().offeringId())
                .setParameter("start", transfer.fixture().startsAt())
                .setParameter("active", List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.PENDING_TRANSFER_VALIDATION,
                        BookingStatus.CONFIRMED))
                .getSingleResult());
    }

    void persistExpired(UUID bookingId) {
        expireHold(bookingId);
        transactions.executeWithoutResult(status ->
                bookings.lockById(bookingId).orElseThrow().expire(LocalDateTime.now(agendaClock)));
    }

    UUID newClient() {
        return transactions.execute(status -> {
            var user = User.registerCustomer("client-" + UUID.randomUUID() + "@example.test", null);
            entities.persist(user);
            var client = new Client(user, "Otra", "Clienta", RegistrationSource.WEB);
            entities.persist(client);
            entities.flush();
            return client.getId();
        });
    }

    org.springframework.test.web.servlet.ResultActions lateApproval(String token, UUID proofId) throws Exception {
        return mvc.perform(post("/api/v1/admin/transfers/" + proofId + "/late-approval")
                .header("Authorization", "Bearer " + token));
    }

    /** Corre las dos tareas a la vez y devuelve el resultado o la excepción de cada una, en orden. */
    @SafeVarargs
    final List<Object> race(java.util.concurrent.Callable<?>... tasks) throws Exception {
        var executor = java.util.concurrent.Executors.newFixedThreadPool(tasks.length);
        try {
            var start = new java.util.concurrent.CountDownLatch(1);
            var futures = new ArrayList<java.util.concurrent.Future<Object>>();
            for (var task : tasks) futures.add(executor.submit(() -> {
                start.await();
                try { return task.call(); } catch (Exception error) { return error; }
            }));
            start.countDown();
            var results = new ArrayList<Object>();
            for (var future : futures) results.add(future.get(60, java.util.concurrent.TimeUnit.SECONDS));
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    /** Cuenta los eventos de confirmación publicados, también desde otros hilos. */
    static class ConfirmedEvents {
        private final java.util.Queue<UUID> bookingIds = new java.util.concurrent.ConcurrentLinkedQueue<>();

        @org.springframework.context.event.EventListener
        public void on(BookingConfirmedEvent event) { bookingIds.add(event.bookingId()); }

        public long count(UUID bookingId) { return bookingIds.stream().filter(bookingId::equals).count(); }
    }

    // ---------------------------------------------------------------- utilidades

    record TransferBooking(Fixture fixture, UUID bookingId, UUID proofId) { }

    TransferBooking transferBooking(LocalDateTime start) {
        var fixture = fixture(start);
        var booking = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        var proof = transferProofs.upload(ownerOf(fixture), booking.bookingId(), new MockMultipartFile("file",
                "comprobante.png", "image/png", com.gestionesteticaintegral.support.fixtures.TransferProofSamples.png()));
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
