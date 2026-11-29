package com.gestionesteticaintegral.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.ObjectMapper;
import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.StaffBookingCancellation;
import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.bookings.service.BookingCancellationService;
import com.gestionesteticaintegral.bookings.service.BookingHoldExpirationService;
import com.gestionesteticaintegral.bookings.service.StaffBookingCancellationService;
import com.gestionesteticaintegral.bookings.service.BookingRequestService;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.DepositType;
import com.gestionesteticaintegral.domain.PaymentConditions;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentMode;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.PaymentStatus;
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
import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;
import com.gestionesteticaintegral.payments.service.BookingRefundService;
import com.gestionesteticaintegral.payments.service.LateTransferReviewService;
import com.gestionesteticaintegral.payments.service.TransferProofService;
import com.gestionesteticaintegral.payments.service.TransferReviewService;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentSettingsRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import jakarta.persistence.EntityManager;

/**
 * Revisión ordinaria de transferencias (issue #26): permisos, efectos de aprobar y rechazar, trazabilidad del
 * rechazo, repeticiones, reversión ante fallos y un único resultado frente a otra resolución, el vencimiento o
 * la cancelación. Las carreras se ordenan con latches y la espera de bloqueos de PostgreSQL, sin pausas fijas.
 * PostgreSQL de Testcontainers compartido con otras clases: las
 * aserciones se limitan a los registros creados en cada prueba. Misma configuración de contexto que
 * {@link TransferProofAdministrationIntegrationTest} para reutilizarlo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TransferProofAdministrationIntegrationTest.ConfirmedEvents.class })
class TransferReviewIntegrationTest {
    static final String REJECTION = "Booking:REJECT_TRANSFER";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    @Autowired TransactionTemplate transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock agendaClock;
    @Autowired AgendaService agenda;
    @Autowired BookingRequestService requests;
    @Autowired TransferProofService transferProofs;
    @Autowired TransferReviewService transferReviews;
    @Autowired BankTransferSettingsService transferSettings;
    @Autowired PaymentSettingsRepository paymentSettings;
    @Autowired TransferProofAdministrationIntegrationTest.ConfirmedEvents confirmedEvents;
    @Autowired BookingRepository bookings;
    @Autowired BookingHoldExpirationService expirations;
    @Autowired BookingCancellationService cancellations;
    @Autowired StaffBookingCancellationService staffCancellations;
    @Autowired LateTransferReviewService lateReviews;
    @Autowired BookingRefundService refunds;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;
    @MockitoSpyBean AuditLogRepository auditLogs;

    @TempDir Path directory;

    @BeforeEach void configure() {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco de prueba", "Estética", "Cuenta corriente", "12345", "UYU", ""));
        transactions.executeWithoutResult(status ->
                paymentSettings.lockCurrent().orElseThrow().update(true, true, true, 12, 24));
    }

    @Test void onlyAdminsSeeAndResolveTransfers() throws Exception {
        var transfer = transferBooking(LocalDateTime.of(2037, 2, 2, 10, 0));
        var admin = tokenOf(newAdmin());
        var owner = tokenOf(ownerOf(transfer.fixture()));
        var collaborator = tokenOf(collaboratorOf(transfer.fixture()));

        for (var token : List.of(owner, collaborator)) {
            mvc.perform(get("/api/v1/admin/transfers/pending").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mvc.perform(get(proofPath(transfer, "file")).header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            approve(token, transfer).andExpect(status().isForbidden());
            reject(token, transfer, "El monto no coincide").andExpect(status().isForbidden());
        }
        mvc.perform(post(proofPath(transfer, "approve"))).andExpect(status().isUnauthorized());
        mvc.perform(post(proofPath(transfer, "reject")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"El monto no coincide\"}")).andExpect(status().isUnauthorized());
        assertPending(transfer);

        // ADMIN la ve en la bandeja y abre el archivo tal como se subió.
        var pending = mvc.perform(get("/api/v1/admin/transfers/pending")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(pending).contains("\"proofId\":\"" + transfer.proofId() + "\"");
        var file = mvc.perform(get(proofPath(transfer, "file")).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(file.getContentType()).isEqualTo("image/png");
        assertThat(file.getContentAsByteArray()).isEqualTo(transfer.content());
    }

    @Test void approvalConfirmsTheBookingOnceAndLaterResolutionsChangeNothing() throws Exception {
        var transfer = transferBooking(LocalDateTime.of(2037, 2, 3, 10, 0));
        var adminId = newAdmin();
        var admin = tokenOf(adminId);

        approve(admin, transfer).andExpect(status().isNoContent());
        var approved = state(transfer);
        assertThat(approved.bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(approved.heldUntil()).isNull();
        assertThat(approved.reviewStatus()).isEqualTo(PaymentProofStatus.ACCEPTED);
        assertThat(approved.reviewedAt()).isNotNull();
        assertThat(approved.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(audits(transfer, "Booking:CONFIRM")).singleElement()
                .satisfies(log -> assertThat(actorOf(log)).isEqualTo(adminId));
        assertThat(confirmedEvents.count(transfer.bookingId())).isEqualTo(1);
        assertThat(transferReviews.pending()).noneMatch(item -> item.proofId().equals(transfer.proofId()));

        // Repetir la aprobación o intentar rechazarla después: 422 y ningún efecto nuevo.
        approve(admin, transfer).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_PENDING"));
        reject(admin, transfer, "El monto no coincide").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_PENDING"));
        assertThat(state(transfer)).isEqualTo(approved);
        assertThat(audits(transfer, "Booking:CONFIRM")).hasSize(1);
        assertThat(audits(transfer, REJECTION)).isEmpty();
        assertThat(confirmedEvents.count(transfer.bookingId())).isEqualTo(1);
    }

    @Test void rejectionRecordsTheAuthenticatedAdminTheReasonAndEveryState() throws Exception {
        var transfer = transferBooking(LocalDateTime.of(2037, 2, 4, 10, 0));
        var adminId = newAdmin();
        var admin = tokenOf(adminId);
        var paymentId = state(transfer).paymentId();
        assertThat(activeBookingsAt(transfer)).isEqualTo(1);

        reject(admin, transfer, "  El monto no coincide  ").andExpect(status().isNoContent());

        var rejected = state(transfer);
        assertThat(rejected.bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(rejected.cancellationReason()).isEqualTo("El monto no coincide");
        assertThat(rejected.cancelledAt()).isNotNull();
        assertThat(rejected.reviewStatus()).isEqualTo(PaymentProofStatus.REJECTED);
        assertThat(rejected.reviewedAt()).isEqualTo(rejected.cancelledAt());
        assertThat(rejected.paymentStatus()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(rejected.paymentReason()).isEqualTo("El monto no coincide");
        assertThat(audits(transfer, REJECTION)).singleElement().satisfies(log -> {
            assertThat(actorOf(log)).isEqualTo(adminId);
            assertThat(log.getEntityId()).isEqualTo(transfer.bookingId());
            assertThat(log.getOccurredAt()).isNotNull();
            assertThat(log.getPreviousState()).isEqualTo("PENDING_TRANSFER_VALIDATION; comprobante="
                    + transfer.proofId() + ":PENDING; pago=" + paymentId + ":PENDING_VALIDATION");
            assertThat(log.getNewState()).isEqualTo(
                    "CANCELLED_BY_BUSINESS; comprobante=REJECTED; pago=REJECTED; motivo=El monto no coincide");
        });
        assertThat(audits(transfer, "Booking:CONFIRM")).isEmpty();
        assertThat(confirmedEvents.count(transfer.bookingId())).isZero();

        // El horario queda libre: otra clienta puede reservarlo.
        assertThat(activeBookingsAt(transfer)).isZero();
        requests.request(new BookingRequestCommand(newClient(), transfer.fixture().offeringId(),
                transfer.fixture().startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        assertThat(activeBookingsAt(transfer)).isEqualTo(1);

        // Repetir el rechazo o aprobarla después: 422, sin otra auditoría ni cambios.
        reject(admin, transfer, "Otro motivo").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_PENDING"));
        approve(admin, transfer).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_PENDING"));
        assertThat(state(transfer)).isEqualTo(rejected);
        assertThat(audits(transfer, REJECTION)).hasSize(1);
        assertThat(audits(transfer, "Booking:CONFIRM")).isEmpty();
    }

    @Test void invalidReasonsLeaveTheTransferPending() throws Exception {
        var transfer = transferBooking(LocalDateTime.of(2037, 2, 5, 10, 0));
        var admin = tokenOf(newAdmin());
        var before = state(transfer);

        for (var body : List.of("{}", "{\"reason\":null}", "{\"reason\":\"\"}", "{\"reason\":\"   \"}",
                json.writeValueAsString(Map.of("reason", "x".repeat(501))))) {
            mvc.perform(post(proofPath(transfer, "reject")).header("Authorization", "Bearer " + admin)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("REJECTION_REASON_REQUIRED"));
        }
        assertThat(state(transfer)).isEqualTo(before);
        assertPending(transfer);
        assertThat(audits(transfer, REJECTION)).isEmpty();

        // El máximo admitido son 500 caracteres.
        reject(admin, transfer, "x".repeat(500)).andExpect(status().isNoContent());
        assertThat(state(transfer).paymentReason()).hasSize(500);
    }

    @Test void aRejectionWithoutAKnownResponsibleChangesNothing() throws Exception {
        var transfer = transferBooking(LocalDateTime.of(2037, 2, 6, 10, 0));
        assertThatThrownBy(() -> transferReviews.reject(UUID.randomUUID(), transfer.proofId(), "El monto no coincide"))
                .isInstanceOf(AccessDeniedException.class);
        assertPending(transfer);
        assertThat(audits(transfer, REJECTION)).isEmpty();
    }

    @Test void aFailedAuditOrWriteRollsBackTheWholeRejection() throws Exception {
        var transfer = transferBooking(LocalDateTime.of(2037, 2, 9, 10, 0));
        var admin = newAdmin();

        doThrow(new IllegalStateException("Falla simulada al auditar")).when(auditLogs).save(
                argThat((AuditLog log) -> log != null && REJECTION.equals(log.getEntity())));
        try {
            assertThatThrownBy(() -> transferReviews.reject(admin, transfer.proofId(), "El monto no coincide"))
                    .hasMessage("Falla simulada al auditar");
        } finally {
            reset(auditLogs);
        }
        assertPending(transfer);
        assertThat(activeBookingsAt(transfer)).isEqualTo(1);

        // Falla real de la base al guardar el comprobante, después de cancelar la reserva y rechazar el pago.
        jdbc.execute("CREATE OR REPLACE FUNCTION issue26_fail_proof() RETURNS trigger AS $$ BEGIN "
                + "RAISE EXCEPTION 'Falla simulada de la base'; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER issue26_fail_proof BEFORE UPDATE ON payment_proofs FOR EACH ROW "
                + "WHEN (OLD.id = '" + transfer.proofId() + "') EXECUTE FUNCTION issue26_fail_proof()");
        try {
            assertThatThrownBy(() -> transferReviews.reject(admin, transfer.proofId(), "El monto no coincide"))
                    .hasStackTraceContaining("Falla simulada de la base");
        } finally {
            jdbc.execute("DROP TRIGGER issue26_fail_proof ON payment_proofs");
            jdbc.execute("DROP FUNCTION issue26_fail_proof()");
        }
        assertPending(transfer);
        assertThat(activeBookingsAt(transfer)).isEqualTo(1);
        assertThat(audits(transfer, REJECTION)).isEmpty();

        transferReviews.reject(admin, transfer.proofId(), "El monto no coincide");
        assertThat(state(transfer).bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(audits(transfer, REJECTION)).hasSize(1);
    }

    @Test void approvalAndRejectionAtOnceLeaveASingleResult() throws Exception {
        var admin = newAdmin();
        for (int attempt = 0; attempt < 3; attempt++) {
            var transfer = transferBooking(LocalDateTime.of(2037, 3, 2, 9 + 2 * attempt, 0));
            var results = race(() -> { transferReviews.approve(admin, transfer.proofId()); return "aprobada"; },
                    () -> { transferReviews.reject(admin, transfer.proofId(), "El monto no coincide"); return "rechazada"; });
            assertThat(results).filteredOn(String.class::isInstance).hasSize(1);
            assertNotPending(results);
            var after = state(transfer);
            if (results.contains("aprobada")) {
                assertThat(after.bookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
                assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.ACCEPTED);
                assertThat(after.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
                assertThat(audits(transfer, "Booking:CONFIRM")).hasSize(1);
                assertThat(audits(transfer, REJECTION)).isEmpty();
                assertThat(confirmedEvents.count(transfer.bookingId())).isEqualTo(1);
            } else {
                assertThat(after.bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
                assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.REJECTED);
                assertThat(after.paymentStatus()).isEqualTo(PaymentStatus.REJECTED);
                assertThat(audits(transfer, REJECTION)).hasSize(1);
                assertThat(audits(transfer, "Booking:CONFIRM")).isEmpty();
                assertThat(confirmedEvents.count(transfer.bookingId())).isZero();
            }
        }
    }

    @Test void twoRejectionsAtOnceRecordASingleDecision() throws Exception {
        var first = newAdmin();
        var second = newAdmin();
        var transfer = transferBooking(LocalDateTime.of(2037, 3, 3, 10, 0));
        var results = race(() -> { transferReviews.reject(first, transfer.proofId(), "El monto no coincide"); return first; },
                () -> { transferReviews.reject(second, transfer.proofId(), "No llegó la transferencia"); return second; });
        assertThat(results).filteredOn(UUID.class::isInstance).hasSize(1);
        assertNotPending(results);
        var winner = (UUID) results.stream().filter(UUID.class::isInstance).findFirst().orElseThrow();
        assertThat(audits(transfer, REJECTION)).singleElement()
                .satisfies(log -> assertThat(actorOf(log)).isEqualTo(winner));
        var after = state(transfer);
        assertThat(after.bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(after.paymentReason()).isEqualTo(after.cancellationReason());
    }

    @Test void aRejectionWaitingForAnExpirationDoesNotOverwriteIt() throws Exception {
        var admin = newAdmin();
        var transfer = transferBooking(LocalDateTime.of(2037, 3, 4, 10, 0));
        expireHold(transfer);

        var results = whileHolding(transfer, "Booking:EXPIRE", () -> expirations.expireDueHolds(),
                () -> { transferReviews.reject(admin, transfer.proofId(), "El monto no coincide"); return "rechazada"; });
        assertNotPending(results.subList(1, 2));
        var after = state(transfer);
        assertThat(after.bookingStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.PENDING);
        assertThat(after.paymentStatus()).isEqualTo(PaymentStatus.PENDING_VALIDATION);
        assertThat(audits(transfer, "Booking:EXPIRE")).hasSize(1);
        assertThat(audits(transfer, REJECTION)).isEmpty();
    }

    @Test void anExpirationWaitingForARejectionFindsItResolved() throws Exception {
        var admin = newAdmin();
        var transfer = transferBooking(LocalDateTime.of(2037, 3, 5, 10, 0));
        expireHold(transfer);

        var results = whileHolding(transfer, REJECTION,
                () -> { transferReviews.reject(admin, transfer.proofId(), "El monto no coincide"); return "rechazada"; },
                () -> expirations.expireDueHolds());
        assertThat(results.getFirst()).isEqualTo("rechazada");
        assertThat(results.get(1)).isInstanceOf(Integer.class);
        var after = state(transfer);
        assertThat(after.bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.REJECTED);
        assertThat(audits(transfer, REJECTION)).hasSize(1);
        assertThat(audits(transfer, "Booking:EXPIRE")).isEmpty();
    }

    @Test void resolutionsWaitingForACancellationDoNotReviveTheBooking() throws Exception {
        var admin = newAdmin();
        var approved = transferBooking(LocalDateTime.of(2037, 3, 6, 10, 0));
        var results = whileHolding(approved, "Booking:CANCEL",
                () -> cancellations.cancelOwn(ownerOf(approved.fixture()), approved.bookingId()),
                () -> { transferReviews.approve(admin, approved.proofId()); return "aprobada"; });
        assertNotPending(results.subList(1, 2));
        assertCancelledByClientWithPendingProof(approved);
        assertThat(audits(approved, "Booking:CONFIRM")).isEmpty();
        assertThat(confirmedEvents.count(approved.bookingId())).isZero();

        var rejected = transferBooking(LocalDateTime.of(2037, 3, 6, 12, 0));
        results = whileHolding(rejected, "Booking:CANCEL",
                () -> cancellations.cancelOwn(ownerOf(rejected.fixture()), rejected.bookingId()),
                () -> { transferReviews.reject(admin, rejected.proofId(), "El monto no coincide"); return "rechazada"; });
        assertNotPending(results.subList(1, 2));
        assertCancelledByClientWithPendingProof(rejected);
        assertThat(audits(rejected, REJECTION)).isEmpty();
    }

    @Test void anAdministrativeCancellationKeepsTheTransferForItsEconomicResolution() throws Exception {
        var adminId = newAdmin();
        var transfer = transferBooking(LocalDateTime.of(2037, 3, 9, 10, 0));
        var reviewToken = staffCancellations.preview(adminId, Role.ADMIN, transfer.bookingId()).reviewToken();

        // La estética cancela mientras otra persona aprueba: la aprobación no reconfirma la reserva.
        var results = whileHolding(transfer, "Booking:CANCEL_BY_BUSINESS",
                () -> staffCancellations.cancel(adminId, Role.ADMIN, transfer.bookingId(),
                        new StaffBookingCancellation.Request(reviewToken, "La profesional no puede atender", null))
                        .cancelled(),
                () -> { transferReviews.approve(adminId, transfer.proofId()); return "aprobada"; });
        assertThat(results.getFirst()).isEqualTo(true);
        assertNotPending(results.subList(1, 2));
        var cancelled = state(transfer);
        assertThat(cancelled.bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(cancelled.reviewStatus()).isEqualTo(PaymentProofStatus.PENDING);
        assertThat(cancelled.paymentStatus()).isEqualTo(PaymentStatus.PENDING_VALIDATION);
        assertThat(audits(transfer, "Booking:CONFIRM")).isEmpty();

        // Si la transferencia se acreditó, la revisión tardía la registra para devolución sin reconfirmar el turno.
        assertThat(lateReviews.approve(adminId, transfer.proofId()).outcome())
                .isEqualTo(LateTransferApproval.Outcome.REFUND_PENDING);
        assertThat(lateReviews.approve(adminId, transfer.proofId()).outcome())
                .isEqualTo(LateTransferApproval.Outcome.REFUND_PENDING);
        var resolved = state(transfer);
        assertThat(resolved.bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(resolved.reviewStatus()).isEqualTo(PaymentProofStatus.ACCEPTED);
        assertThat(resolved.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
        assertThat(auditLogs.findByEntityId(resolved.paymentId())).singleElement().satisfies(log -> {
            assertThat(log.getEntity()).isEqualTo("Payment:APPROVE_CANCELLED_BOOKING");
            assertThat(actorOf(log)).isEqualTo(adminId);
        });
        assertThat(confirmedEvents.count(transfer.bookingId())).isZero();
        assertThat(refunds.pending()).anyMatch(item -> item.paymentId().equals(resolved.paymentId()));
    }

    // ---------------------------------------------------------------- utilidades

    void assertCancelledByClientWithPendingProof(TransferBooking transfer) {
        var after = state(transfer);
        assertThat(after.bookingStatus()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(after.reviewStatus()).isEqualTo(PaymentProofStatus.PENDING);
        assertThat(after.paymentStatus()).isEqualTo(PaymentStatus.PENDING_VALIDATION);
        assertThat(audits(transfer, "Booking:CANCEL")).hasSize(1);
    }

    /** Hay al menos un fallo y cada fallo es el esperado para una transferencia ya resuelta. */
    static void assertNotPending(List<Object> results) {
        assertThat(results).filteredOn(Throwable.class::isInstance).isNotEmpty().allSatisfy(error -> {
            assertThat(error).isInstanceOf(BusinessRuleException.class);
            assertThat(((BusinessRuleException) error).getCode()).isEqualTo("TRANSFER_NOT_PENDING");
        });
    }

    void expireHold(TransferBooking transfer) {
        transactions.executeWithoutResult(status -> ReflectionTestUtils.setField(
                bookings.lockById(transfer.bookingId()).orElseThrow(), "heldUntil",
                LocalDateTime.now(agendaClock).minusMinutes(1)));
    }

    /**
     * Orden forzado sin pausas fijas: {@code holder} se detiene al auditar su cambio sobre la reserva (con la
     * reserva bloqueada y sin confirmar); recién entonces arranca {@code contender}, y {@code holder} sigue
     * cuando PostgreSQL muestra a {@code contender} esperando un bloqueo. Devuelve los dos resultados.
     */
    List<Object> whileHolding(TransferBooking transfer, String auditEntity, Callable<?> holder, Callable<?> contender)
            throws Exception {
        var paused = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        // El repositorio es una interfaz: se delega en la respuesta del espía, que llama al repositorio real.
        var repository = mockingDetails(auditLogs).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocation -> {
            paused.countDown();
            if (!resume.await(60, TimeUnit.SECONDS)) throw new IllegalStateException("La prueba no reanudó");
            return repository.answer(invocation);
        }).when(auditLogs).save(argThat((AuditLog log) -> log != null && auditEntity.equals(log.getEntity())
                && transfer.bookingId().equals(log.getEntityId())));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> outcome(holder));
            assertThat(paused.await(60, TimeUnit.SECONDS)).as("la primera operación llegó a la auditoría").isTrue();
            var waitingBefore = lockWaits();
            var second = executor.submit(() -> outcome(contender));
            awaitLockWait(waitingBefore, second);
            resume.countDown();
            return List.of(first.get(60, TimeUnit.SECONDS), second.get(60, TimeUnit.SECONDS));
        } finally {
            resume.countDown();
            reset(auditLogs);
            executor.shutdownNow();
        }
    }

    static Object outcome(Callable<?> task) {
        try { return task.call(); } catch (Exception error) { return error; }
    }

    int lockWaits() {
        return jdbc.queryForObject("select count(*) from pg_locks where not granted", Integer.class);
    }

    /** Espera a que la segunda operación quede bloqueada en PostgreSQL; falla si termina antes o no se bloquea. */
    void awaitLockWait(int waitingBefore, Future<?> contender) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (lockWaits() <= waitingBefore) {
            if (contender.isDone()) throw new AssertionError("La segunda operación terminó sin esperar el bloqueo");
            if (System.nanoTime() > deadline) throw new AssertionError("La segunda operación no llegó a bloquearse");
            Thread.onSpinWait();
        }
    }

    /** Corre las tareas a la vez y devuelve el resultado o la excepción de cada una, en orden. */
    @SafeVarargs
    final List<Object> race(Callable<?>... tasks) throws Exception {
        var executor = Executors.newFixedThreadPool(tasks.length);
        try {
            var start = new CountDownLatch(1);
            var futures = new ArrayList<Future<Object>>();
            for (var task : tasks) futures.add(executor.submit(() -> {
                start.await();
                return outcome(task);
            }));
            start.countDown();
            var results = new ArrayList<Object>();
            for (var future : futures) results.add(future.get(60, TimeUnit.SECONDS));
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    record Fixture(UUID clientId, UUID professionalId, UUID offeringId, LocalDateTime startsAt) { }

    record TransferBooking(Fixture fixture, UUID bookingId, UUID proofId, byte[] content) { }

    record ReviewState(BookingStatus bookingStatus, LocalDateTime heldUntil, LocalDateTime cancelledAt,
            String cancellationReason, PaymentProofStatus reviewStatus, LocalDateTime reviewedAt, UUID paymentId,
            PaymentStatus paymentStatus, String paymentReason) { }

    ReviewState state(TransferBooking transfer) {
        return transactions.execute(status -> {
            entities.clear();
            var booking = entities.find(Booking.class, transfer.bookingId());
            var proof = entities.find(PaymentProof.class, transfer.proofId());
            var payment = proof.getPayment();
            return new ReviewState(booking.getStatus(), booking.getHeldUntil(), booking.getCancelledAt(),
                    booking.getCancellationReason(), proof.getReviewStatus(), proof.getReviewedAt(), payment.getId(),
                    payment.getStatus(), payment.getStatusReason());
        });
    }

    void assertPending(TransferBooking transfer) {
        var current = state(transfer);
        assertThat(current.bookingStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        assertThat(current.cancelledAt()).isNull();
        assertThat(current.reviewStatus()).isEqualTo(PaymentProofStatus.PENDING);
        assertThat(current.reviewedAt()).isNull();
        assertThat(current.paymentStatus()).isEqualTo(PaymentStatus.PENDING_VALIDATION);
        assertThat(current.paymentReason()).isNull();
    }

    List<AuditLog> audits(TransferBooking transfer, String entity) {
        return auditLogs.findByEntityId(transfer.bookingId()).stream()
                .filter(log -> log.getEntity().equals(entity)).toList();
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

    static String proofPath(TransferBooking transfer, String action) {
        return "/api/v1/admin/transfers/" + transfer.proofId() + "/" + action;
    }

    ResultActions approve(String token, TransferBooking transfer) throws Exception {
        return mvc.perform(post(proofPath(transfer, "approve")).header("Authorization", "Bearer " + token));
    }

    ResultActions reject(String token, TransferBooking transfer, String reason) throws Exception {
        return mvc.perform(post(proofPath(transfer, "reject")).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("reason", reason))));
    }

    TransferBooking transferBooking(LocalDateTime start) throws Exception {
        var fixture = fixture(start);
        var booking = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        var content = png();
        var proof = transferProofs.upload(ownerOf(fixture), booking.bookingId(),
                new MockMultipartFile("file", "comprobante.png", "image/png", content));
        return new TransferBooking(fixture, booking.bookingId(), proof.proofId(), content);
    }

    /** Imagen PNG completa y legible, para que la carga sea válida con cualquier validación de contenido. */
    static byte[] png() throws java.io.IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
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
            var user = User.createAdministrativeUser("review-admin-" + UUID.randomUUID() + "@example.test",
                    null, Role.ADMIN);
            entities.persist(user);
            entities.flush();
            return user.getId();
        });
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
            return new Fixture(client.getId(), professional.getId(), offering.getId(), start);
        });
    }
}
