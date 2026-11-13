package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.BookingQueryDetails;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.BookingRequestResult;
import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.payments.dto.BankTransferSettingsDetails;
import com.gestionesteticaintegral.payments.dto.TransferReviewPending;

import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;
import com.gestionesteticaintegral.payments.service.TransferProofService;
import com.gestionesteticaintegral.payments.service.TransferReviewService;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

import java.math.BigDecimal;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingRequestServiceIntegrationTest {
    @Autowired BookingRequestService requests;
    @Autowired BookingHoldExpirationService holdExpiration;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @MockitoSpyBean BookingRepository bookings;
    @Autowired AgendaService agenda;
    @Autowired EntityManager entities;
    @Autowired TransactionTemplate transactions;
    @Autowired Clock agendaClock;
    @Autowired BankTransferSettingsService transferSettings;
    @Autowired TransferProofService transferProofs;
    @Autowired TransferReviewService transferReviews;
    @Autowired BookingQueryService bookingQueries;
    @Autowired StaffBookingService staffBookings;
    @Autowired com.gestionesteticaintegral.payments.service.PaymentConditionsService paymentConditions;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    private record Fixture(UUID clientId, UUID professionalId, UUID offeringId,
            UUID treatmentId, LocalDateTime startsAt) { }

    @BeforeEach void configureBankTransfer() {
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco de prueba", "Estética", "Cuenta corriente", "12345", "UYU", ""));
    }

    @Test void authenticatedHttpRetryCreatesOnePendingBooking() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 6, 15, 10, 0));
        long before = bookings.count();
        var token = transactions.execute(status -> {
            var client = entities.find(Client.class, fixture.clientId());
            return jwt.generateToken(client.getUser());
        });
        var key = UUID.randomUUID();
        var body = """
                {"professionalServiceId":"%s","startsAt":"%s",
                 "paymentMethod":"BANK_TRANSFER"}
                """.formatted(fixture.offeringId(), fixture.startsAt());
        var first = mvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andReturn();
        var second = mvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        assertThat(second.getResponse().getContentAsString())
                .isEqualTo(first.getResponse().getContentAsString());
        assertThat(bookings.count()).isEqualTo(before + 1);
    }

    @Test void mercadoPagoDoesNotCreateABookingUntilItsIntegrationExists() {
        var fixture = fixture(LocalDateTime.of(2035, 6, 18, 10, 0));
        long before = bookings.count();
        assertThatThrownBy(() -> requests.request(command(fixture,
                PaymentMethod.MERCADO_PAGO, UUID.randomUUID())))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("PAYMENT_METHOD_UNAVAILABLE"));
        assertThat(bookings.count()).isEqualTo(before);
    }

    @Test void ownBookingEndpointsDoNotExposeAnotherClientsReservation() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 6, 20, 10, 0));
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));
        var otherClient = newClient();
        var tokens = transactions.execute(status -> List.of(
                jwt.generateToken(entities.find(Client.class, fixture.clientId()).getUser()),
                jwt.generateToken(entities.find(Client.class, otherClient).getUser())));
        mvc.perform(get("/api/v1/bookings/mine").header("Authorization", "Bearer " + tokens.get(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingId").value(created.bookingId().toString()));
        mvc.perform(get("/api/v1/bookings/" + created.bookingId())
                        .header("Authorization", "Bearer " + tokens.get(1)))
                .andExpect(status().isNotFound());
    }

    @Test void clientCanListOwnBookingAndProofWaitsForAdministrativeValidation(@TempDir java.nio.file.Path directory) {
        var fixture = fixture(LocalDateTime.of(2035, 6, 19, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        var owner = transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
        assertThat(bookingQueries.mine(owner)).extracting(BookingQueryDetails::bookingId)
                .contains(created.bookingId());
        var otherClient = newClient();
        var otherOwner = transactions.execute(status -> entities.find(Client.class, otherClient).getUser().getId());
        assertThatThrownBy(() -> bookingQueries.mineById(otherOwner, created.bookingId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(bookingQueries.mineById(owner, created.bookingId()).transferDetails().bankName())
                .isEqualTo("Banco de prueba");
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco nuevo", "Estética", "Cuenta corriente", "67890", "UYU", ""));
        assertThat(bookingQueries.mineById(owner, created.bookingId()).transferDetails().bankName())
                .isEqualTo("Banco de prueba");

        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var png = new MockMultipartFile("file", "receipt.png", "image/png",
                new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
        assertThatThrownBy(() -> transferProofs.upload(otherOwner, created.bookingId(), png))
                .isInstanceOf(ResourceNotFoundException.class);
        var receipt = transferProofs.upload(owner, created.bookingId(), png);
        assertThat(receipt.bookingStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        assertThat(bookingQueries.mineById(owner, created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        assertThat(transferReviews.pending()).extracting(TransferReviewPending::proofId)
                .contains(receipt.proofId());
        var professionalUser = transactions.execute(status -> entities.find(ProfessionalService.class,
                fixture.offeringId()).getProfessional().getUser().getId());
        var adminUser = transactions.execute(status -> {
            var admin = User.createAdministrativeUser("transfer-admin-" + UUID.randomUUID() + "@example.test",
                    null, Role.ADMIN);
            entities.persist(admin);
            entities.flush();
            return admin.getId();
        });
        assertThat(staffBookings.pending(professionalUser, Role.COLLABORATOR, null)).isEmpty();
        assertThat(staffBookings.pending(adminUser, Role.ADMIN, fixture.professionalId()))
                .extracting(StaffBookingPending::proofId).contains(receipt.proofId());
        assertThatThrownBy(() -> transferProofs.upload(owner, created.bookingId(), png))
                .isInstanceOf(BusinessRuleException.class);
        transferReviews.approve(receipt.proofId());
        assertThat(bookingQueries.mineById(owner, created.bookingId()).status())
                .isEqualTo(BookingStatus.CONFIRMED);
    }
    @Test void publicPreviewUsesLiveAvailabilityAndServerPrices() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 6, 16, 10, 0));
        var url = "/api/v1/bookings/preview";
        mvc.perform(get(url).param("professionalServiceId", fixture.offeringId().toString())
                        .param("startsAt", fixture.startsAt().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceName").value("Tratamiento de prueba"))
                .andExpect(jsonPath("$.professionalName").value("Profesional de prueba"))
                .andExpect(jsonPath("$.price").value(1000.0))
                .andExpect(jsonPath("$.deposit").value(200.0));
        requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        mvc.perform(get(url).param("professionalServiceId", fixture.offeringId().toString())
                        .param("startsAt", fixture.startsAt().toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLOT_UNAVAILABLE"));
    }

    @Test void professionalOnlySeesAndApprovesOwnPendingCashWhileAdminCanFilterEveryone() throws Exception {
        var first = fixture(LocalDateTime.of(2035, 6, 21, 10, 0));
        allowCashWithoutDeposit(first);
        var secondOffering = anotherProfessionalFor(first);
        var firstBooking = requests.request(command(first, PaymentMethod.CASH, UUID.randomUUID()));
        var secondBooking = requests.request(new BookingRequestCommand(newClient(),
                secondOffering, first.startsAt(), PaymentMethod.CASH, UUID.randomUUID()));
        var ids = transactions.execute(status -> {
            var firstUserId = entities.find(Professional.class, first.professionalId()).getUser().getId();
            var secondUserId = entities.find(ProfessionalService.class, secondOffering)
                    .getProfessional().getUser().getId();
            var admin = User.createAdministrativeUser("admin-" + UUID.randomUUID() + "@example.test",
                    null, Role.ADMIN);
            entities.persist(admin);
            entities.flush();
            var secondProfessionalId = entities.find(ProfessionalService.class, secondOffering)
                    .getProfessional().getId();
            return List.of(firstUserId, secondUserId, admin.getId(), secondProfessionalId);
        });
        var firstToken = transactions.execute(status -> jwt.generateToken(entities.find(User.class, ids.get(0))));
        var adminToken = transactions.execute(status -> jwt.generateToken(entities.find(User.class, ids.get(2))));

        mvc.perform(get("/api/v1/staff/bookings/pending")
                        .header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingId").value(firstBooking.bookingId().toString()))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/staff/bookings/pending")
                        .header("Authorization", "Bearer " + firstToken)
                        .param("professionalId", ids.get(3).toString()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/staff/bookings/" + secondBooking.bookingId() + "/approve-cash")
                        .header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/staff/bookings/pending")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("professionalId", first.professionalId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(post("/api/v1/staff/bookings/" + secondBooking.bookingId() + "/approve-cash")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        assertThat(bookings.findById(secondBooking.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);
        mvc.perform(post("/api/v1/staff/bookings/" + firstBooking.bookingId() + "/approve-cash")
                        .header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isNoContent());
        assertThat(bookings.findById(firstBooking.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);
        mvc.perform(get("/api/v1/staff/bookings").header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingId").value(firstBooking.bookingId().toString()))
                .andExpect(jsonPath("$[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/v1/staff/bookings").header("Authorization", "Bearer " + adminToken)
                        .param("professionalId", ids.get(3).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingId").value(secondBooking.bookingId().toString()))
                .andExpect(jsonPath("$.length()").value(1));
        var allHistory = mvc.perform(get("/api/v1/staff/bookings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(allHistory).contains(firstBooking.bookingId().toString(),
                secondBooking.bookingId().toString());
    }
    @Test void createsPendingBookingsWithConfiguredHoldsAndHistoricalAmounts() {
        var online = fixture(LocalDateTime.of(2035, 6, 8, 10, 0));
        var now = LocalDateTime.now(agendaClock);
        var result = requests.request(command(online, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        assertThat(result.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(result.endsAt()).isEqualTo(online.startsAt().plusHours(1));
        assertThat(result.agreedPrice()).isEqualByComparingTo("1000.00");
        assertThat(result.agreedDeposit()).isEqualByComparingTo("200.00");
        assertThat(result.heldUntil()).isBetween(now.plusHours(12).minusMinutes(1),
                now.plusHours(12).plusMinutes(1));

        transactions.executeWithoutResult(status -> {
            var treatment = entities.find(TreatmentService.class, online.treatmentId());
            treatment.updateDetails(treatment.getName(), 60,
                    new BigDecimal("1500.00"), new BigDecimal("300.00"));
            entities.flush();
        });
        var stored = bookings.findById(result.bookingId()).orElseThrow();
        assertThat(stored.getAgreedPrice()).isEqualByComparingTo("1000.00");
        assertThat(stored.getAgreedDeposit()).isEqualByComparingTo("200.00");

        var transfer = fixture(LocalDateTime.of(2035, 6, 9, 10, 0));
        var transferResult = requests.request(command(transfer, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        assertThat(transferResult.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(transferResult.heldUntil()).isBetween(now.plusHours(12).minusMinutes(1),
                now.plusHours(12).plusMinutes(1));

        var cash = fixture(LocalDateTime.of(2035, 6, 10, 10, 0));
        allowCashWithoutDeposit(cash);
        var cashResult = requests.request(command(cash, PaymentMethod.CASH, UUID.randomUUID()));
        assertThat(cashResult.status()).isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
        assertThat(cashResult.heldUntil()).isBetween(now.plusHours(24).minusMinutes(1),
                now.plusHours(24).plusMinutes(1));
    }

    @Test void retryReturnsOriginalBookingAndReusingKeyWithDifferentInputConflicts() {
        var fixture = fixture(LocalDateTime.of(2035, 6, 11, 10, 0));
        allowCashWithoutDeposit(fixture);
        long before = bookings.count();
        var key = UUID.randomUUID();
        var command = command(fixture, PaymentMethod.CASH, key);
        var first = requests.request(command);
        var replay = requests.request(command);
        assertThat(replay.bookingId()).isEqualTo(first.bookingId());
        assertThat(bookings.count()).isEqualTo(before + 1);
        assertThatThrownBy(() -> requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, key)))
                .isInstanceOfSatisfying(ConflictException.class,
                        error -> assertThat(error.getCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED"));
        assertThat(bookings.count()).isEqualTo(before + 1);
    }

    @Test void sameProfessionalConflictsWhileAnotherProfessionalCanBookInParallel() {
        var fixture = fixture(LocalDateTime.of(2035, 6, 12, 10, 0));
        allowCashWithoutDeposit(fixture);
        var otherClient = newClient();
        var otherOffering = anotherProfessionalFor(fixture);
        long before = bookings.count();
        requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));

        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(otherClient,
                fixture.offeringId(), fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID())))
                .isInstanceOfSatisfying(ConflictException.class,
                        error -> assertThat(error.getCode()).isEqualTo("SLOT_UNAVAILABLE"));
        var parallel = requests.request(new BookingRequestCommand(otherClient,
                otherOffering, fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID()));
        assertThat(parallel.bookingId()).isNotNull();
        assertThat(bookings.count()).isEqualTo(before + 2);
    }

    @Test void failedInsertRollsBackBookingAndItsHold() {
        var fixture = fixture(LocalDateTime.of(2035, 6, 14, 10, 0));
        allowCashWithoutDeposit(fixture);
        long before = bookings.count();
        try {
            doAnswer(invocation -> {
                var booking = invocation.getArgument(0, Booking.class);
                entities.persist(booking);
                entities.flush();
                throw new DataIntegrityViolationException("Synthetic failure after booking insert");
            }).when(bookings).saveAndFlush(any(Booking.class));
            assertThatThrownBy(() -> requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID())))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            reset(bookings);
        }
        assertThat(bookings.count()).isEqualTo(before);
    }
    @Test void simultaneousRequestsForOneProfessionalProduceOneBooking() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 6, 13, 10, 0));
        allowCashWithoutDeposit(fixture);
        var clientIds = List.of(fixture.clientId(), newClient());
        long before = bookings.count();
        var ready = new CountDownLatch(2);
        var gate = new CountDownLatch(1);
        List<Object> results = new ArrayList<>();

        try (var pool = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> pending = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                int index = i;
                pending.add(pool.submit(() -> {
                    ready.countDown();
                    gate.await();
                    try {
                        return requests.request(new BookingRequestCommand(clientIds.get(index),
                                fixture.offeringId(), fixture.startsAt(), PaymentMethod.CASH,
                                UUID.randomUUID()));
                    } catch (RuntimeException failure) {
                        return failure;
                    }
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            gate.countDown();
            for (var future : pending) results.add(future.get(15, TimeUnit.SECONDS));
        }
        assertThat(results.stream().filter(value -> value instanceof BookingRequestResult).count())
                .isEqualTo(1);
        assertThat(results.stream().filter(value -> value instanceof ConflictException).count())
                .isEqualTo(1);
        assertThat(bookings.count()).isEqualTo(before + 1);
    }

    @Test void expiredHoldReleasesTheSlotForAnotherClient() {
        var fixture = fixture(LocalDateTime.of(2035, 6, 22, 10, 0));
        allowCashWithoutDeposit(fixture);
        var otherClient = newClient();
        long before = bookings.count();
        var first = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));

        transactions.executeWithoutResult(status -> entities
                .createQuery("update Booking b set b.heldUntil = :past where b.id = :id")
                .setParameter("past", LocalDateTime.now(agendaClock).minusHours(1))
                .setParameter("id", first.bookingId())
                .executeUpdate());

        var second = requests.request(new BookingRequestCommand(otherClient,
                fixture.offeringId(), fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID()));
        assertThat(second.bookingId()).isNotNull();
        assertThat(second.bookingId()).isNotEqualTo(first.bookingId());
        assertThat(bookings.count()).isEqualTo(before + 2);
    }

    @Test void expireDueHoldsMarksOnlyOverdueBookingsAsExpired() {
        // A: retención vencida
        var overdueFixture = fixture(LocalDateTime.of(2035, 6, 23, 10, 0));
        allowCashWithoutDeposit(overdueFixture);
        var overdue = requests.request(command(overdueFixture, PaymentMethod.CASH, UUID.randomUUID()));
        transactions.executeWithoutResult(status -> entities
                .createQuery("update Booking b set b.heldUntil = :past where b.id = :id")
                .setParameter("past", LocalDateTime.now(agendaClock).minusHours(1))
                .setParameter("id", overdue.bookingId())
                .executeUpdate());

        // C: retención vigente
        var activeFixture = fixture(LocalDateTime.of(2035, 6, 24, 10, 0));
        allowCashWithoutDeposit(activeFixture);
        var active = requests.request(command(activeFixture, PaymentMethod.CASH, UUID.randomUUID()));

        holdExpiration.expireDueHolds();

        var expiredBooking = bookings.findById(overdue.bookingId()).orElseThrow();
        assertThat(expiredBooking.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(expiredBooking.getHeldUntil()).isNull();

        var activeBooking = bookings.findById(active.bookingId()).orElseThrow();
        assertThat(activeBooking.getStatus()).isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
        assertThat(activeBooking.getHeldUntil()).isNotNull();
    }

    @Test void fullPaymentAndPolicySnapshotSurviveLaterChangesAndRetries(@TempDir java.nio.file.Path directory) {
        var fixture = fixture(LocalDateTime.of(2035, 7, 2, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        var command = new BookingRequestCommand(fixture.clientId(), fixture.offeringId(), fixture.startsAt(),
                PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), PaymentChoice.FULL, policy.version());
        var created = requests.request(command);
        assertThat(created.requestedPaymentAmount()).isEqualByComparingTo("1000");
        paymentConditions.update(fixture.treatmentId(), new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(
                PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO, false, true, policy.version()));
        assertThat(requests.request(command).bookingId()).isEqualTo(created.bookingId());
        transactions.executeWithoutResult(status -> {
            var booking = entities.find(Booking.class, created.bookingId());
            assertThat(booking.getPaymentConditionsSnapshot()).contains("mode=DEPOSIT", "minimum=200");
            assertThat(booking.getAgreedDeposit()).isEqualByComparingTo("200");
        });
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        UUID owner = transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
        var receipt = transferProofs.upload(owner, created.bookingId(), new MockMultipartFile(
                "file", "receipt.pdf", "application/pdf", new byte[]{'%', 'P', 'D', 'F', 1}));
        transactions.executeWithoutResult(status -> {
            var proof = entities.find(PaymentProof.class, receipt.proofId());
            assertThat(proof.getPayment().getAmount()).isEqualByComparingTo("1000");
        });
    }

    @Test void zeroDepositRequiresAdminApprovalAndStillOccupiesTheSlot() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 3, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        var updated = paymentConditions.update(fixture.treatmentId(), new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(
                PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO, false, false, policy.version()));
        var created = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(), fixture.startsAt(),
                PaymentMethod.NO_UPFRONT, UUID.randomUUID(), PaymentChoice.DEPOSIT, updated.version()));
        assertThat(created.status()).isEqualTo(BookingStatus.PENDING_ADMIN_APPROVAL);
        assertThat(created.requestedPaymentAmount()).isEqualByComparingTo("0");
        assertThat(agenda.isAvailable(fixture.offeringId(), fixture.startsAt(), fixture.startsAt().plusHours(1))).isFalse();
        staffBookings.approveWithoutUpfrontPayment(created.bookingId());
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test void cashIsRejectedWhenTheServiceRequiresADeposit() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 6, 10, 0));
        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class);
        var policy = paymentConditions.get(fixture.treatmentId());
        assertThat(policy.cashEnabled()).isFalse();
        assertThatThrownBy(() -> paymentConditions.update(fixture.treatmentId(),
                new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(PaymentMode.DEPOSIT,
                        DepositType.FIXED_AMOUNT, new BigDecimal("200"), true, true, policy.version())))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test void freeServiceWaitsForAdminAndAnExpiredRequestReleasesItsSlot() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 5, 10, 0));
        transactions.executeWithoutResult(status -> entities.find(TreatmentService.class, fixture.treatmentId())
                .updateDetails("Servicio gratuito", 60, BigDecimal.ZERO, BigDecimal.ZERO));
        var created = requests.request(command(fixture, PaymentMethod.NO_UPFRONT, UUID.randomUUID()));
        assertThat(created.status()).isEqualTo(BookingStatus.PENDING_ADMIN_APPROVAL);
        assertThat(created.requestedPaymentAmount()).isEqualByComparingTo("0");
        transactions.executeWithoutResult(status -> entities.createQuery("update Booking b set b.heldUntil = :past where b.id = :id")
                .setParameter("past", LocalDateTime.now(agendaClock).minusHours(1)).setParameter("id", created.bookingId()).executeUpdate());
        assertThatThrownBy(() -> staffBookings.approveWithoutUpfrontPayment(created.bookingId()))
                .isInstanceOf(BusinessRuleException.class);
        holdExpiration.expireDueHolds();
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(agenda.isAvailable(fixture.offeringId(), fixture.startsAt(), fixture.startsAt().plusHours(1))).isTrue();
    }

    @Test void disabledMethodAndStalePreviewCannotStartANewBooking() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 4, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        paymentConditions.update(fixture.treatmentId(), new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(
                PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO, false, true, policy.version()));
        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID(), PaymentChoice.FULL, policy.version())))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class);
    }

    private void allowCashWithoutDeposit(Fixture fixture) {
        transactions.executeWithoutResult(status -> {
            var treatment = entities.find(TreatmentService.class, fixture.treatmentId());
            treatment.updateDetails(treatment.getName(), treatment.getDurationMinutes(), treatment.getCurrentPrice(), BigDecimal.ZERO);
        });
    }

    private BookingRequestCommand command(Fixture fixture, PaymentMethod method, UUID key) {
        return new BookingRequestCommand(fixture.clientId(),
                fixture.offeringId(), fixture.startsAt(), method, key);
    }

    private Fixture fixture(LocalDateTime start) {
        return transactions.execute(status -> {
            if (agenda.get().version() < 0) {
                var hours = java.util.stream.IntStream.rangeClosed(1, 7)
                        .mapToObj(day -> new AgendaDefinition.WeeklySlot(day,
                                LocalTime.of(9, 0), LocalTime.of(18, 0))).toList();
                agenda.replace(-1, new AgendaDefinition(hours, List.of(), 1));
            }
            var client = createClient();
            var user = User.createAdministrativeUser("professional-" + UUID.randomUUID() + "@example.test",
                    null, Role.COLLABORATOR);
            entities.persist(user);
            var professional = new Professional(user, "Profesional de prueba");
            entities.persist(professional);
            var treatment = new TreatmentService("Tratamiento de prueba", 60,
                    new BigDecimal("1000.00"), new BigDecimal("200.00"));
            treatment.publish();
            entities.persist(treatment);
            var offering = new ProfessionalService(professional, treatment, AvailabilityMode.GENERAL);
            entities.persist(offering);
            entities.persist(new ProfessionalAvailability(professional, start.getDayOfWeek(),
                    LocalTime.of(9, 0), LocalTime.of(18, 0),
                    start.toLocalDate(), start.toLocalDate()));
            entities.flush();
            return new Fixture(client.getId(), professional.getId(), offering.getId(),
                    treatment.getId(), start);
        });
    }

    private UUID newClient() {
        return transactions.execute(status -> {
            var client = createClient();
            entities.flush();
            return client.getId();
        });
    }

    private Client createClient() {
        var user = User.registerCustomer("client-" + UUID.randomUUID() + "@example.test", null);
        entities.persist(user);
        var client = new Client(user, "Cliente", "Prueba", RegistrationSource.WEB);
        entities.persist(client);
        return client;
    }

    private UUID anotherProfessionalFor(Fixture fixture) {
        return transactions.execute(status -> {
            var user = User.createAdministrativeUser("professional-" + UUID.randomUUID() + "@example.test",
                    null, Role.COLLABORATOR);
            entities.persist(user);
            var professional = new Professional(user, "Otra profesional");
            entities.persist(professional);
            var treatment = entities.find(TreatmentService.class, fixture.treatmentId());
            var offering = new ProfessionalService(professional, treatment, AvailabilityMode.GENERAL);
            entities.persist(offering);
            entities.persist(new ProfessionalAvailability(professional, fixture.startsAt().getDayOfWeek(),
                    LocalTime.of(9, 0), LocalTime.of(18, 0),
                    fixture.startsAt().toLocalDate(), fixture.startsAt().toLocalDate()));
            entities.flush();
            return offering.getId();
        });
    }
}
