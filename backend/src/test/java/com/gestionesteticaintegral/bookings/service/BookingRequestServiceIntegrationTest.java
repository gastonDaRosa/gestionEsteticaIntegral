package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.bookings.dto.BookingReschedule;
import com.gestionesteticaintegral.bookings.dto.BookingQueryDetails;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.BookingRequestResult;
import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.bookings.dto.StaffBookingRegistration;
import com.gestionesteticaintegral.clients.dto.BookingClient;
import com.gestionesteticaintegral.clients.service.BookingClientService;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.DepositType;
import com.gestionesteticaintegral.domain.Notification;
import com.gestionesteticaintegral.domain.PaymentChoice;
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
import com.gestionesteticaintegral.payments.service.MercadoPagoCheckoutService;
import com.gestionesteticaintegral.payments.service.MercadoPagoCommunicationException;
import com.gestionesteticaintegral.payments.service.MercadoPagoOrdersClient;
import com.gestionesteticaintegral.payments.service.MercadoPagoWebhookService;
import com.gestionesteticaintegral.payments.dto.BankTransferSettingsDetails;
import com.gestionesteticaintegral.payments.dto.TransferReviewPending;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;
import com.gestionesteticaintegral.payments.service.TransferProofService;
import com.gestionesteticaintegral.payments.service.TransferReviewService;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.LatePaymentIncidentRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;
import com.gestionesteticaintegral.support.fixtures.TransferProofSamples;

import jakarta.persistence.EntityManager;

@SpringBootTest(properties = {
        "app.integrations.mercado-pago.webhook-secret=integration-test-secret",
        "app.integrations.mercado-pago.application-id=application-test-456",
        "app.integrations.mercado-pago.seller-user-id=seller-test-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingRequestServiceIntegrationTest {
    @MockitoSpyBean AuditLogRepository auditLogs;
    @Autowired BookingRequestService requests;
    @Autowired BookingRescheduleService reschedules;
    @Autowired com.gestionesteticaintegral.payments.service.PaymentSettingsService globalPayments;
    @Autowired com.gestionesteticaintegral.repository.PaymentSettingsRepository paymentSettingsRepository;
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
    @Autowired MercadoPagoCheckoutService mercadoPagoCheckouts;
    @MockitoSpyBean MercadoPagoOrderRepository mercadoPagoOrders;
    @Autowired PaymentRepository payments;
    @Autowired LatePaymentIncidentRepository latePaymentIncidents;
    @MockitoSpyBean NotificationRepository notifications;
    @Autowired MercadoPagoWebhookService mercadoPagoWebhooks;
    @MockitoSpyBean BookingConfirmationService confirmations;
    @MockitoSpyBean com.gestionesteticaintegral.repository.OnlinePaymentContinuationRepository continuationTasks;
    @Autowired com.gestionesteticaintegral.repository.OnlinePaymentNoticeRepository noticeTasks;
    @Autowired com.gestionesteticaintegral.repository.OnlinePaymentVerificationRepository verificationHistory;
    @Autowired com.gestionesteticaintegral.payments.service.OnlinePaymentContinuationService continuationWorker;
    @Autowired com.gestionesteticaintegral.notifications.service.OnlinePaymentNotificationService notificationWorker;
    @Autowired StaffBookingService staffBookings;
    @Autowired StaffBookingRegistrationService manualBookings;
    @Autowired BookingClientService bookingClients;
    @MockitoBean MercadoPagoOrdersClient mercadoPagoClient;
    @Autowired com.gestionesteticaintegral.payments.service.PaymentConditionsService paymentConditions;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    private record Fixture(UUID clientId, UUID professionalId, UUID offeringId,
            UUID treatmentId, LocalDateTime startsAt) { }

    @BeforeEach void configureBankTransfer() {
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco de prueba", "Estética", "Cuenta corriente", "12345", "UYU", ""));
        when(mercadoPagoClient.isConfigured()).thenReturn(true);
        transactions.executeWithoutResult(status -> {
            var global = paymentSettingsRepository.lockCurrent().orElseThrow();
            global.update(true, true, true, 12, 24);
        });
    }

    @Test void staffCreatesClientsWithAnOptionalIdentityDocument() throws Exception {
        var adminToken = transactions.execute(status -> jwt.generateToken(entities.find(User.class, registrationAdmin())));
        String email = "ci-" + UUID.randomUUID() + "@example.test";
        var body = "{\"firstName\":\"Carla\",\"lastName\":\"Pérez\",\"email\":\"" + email
                + "\",\"identityDocument\":\"1.234.567-8\"}";
        mvc.perform(post("/api/v1/staff/booking-clients").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        String stored = transactions.execute(status -> entities.createQuery(
                "select c.identityDocument from Client c where c.user.emailAccess = :email", String.class)
                .setParameter("email", email).getSingleResult());
        assertThat(stored).isEqualTo("12345678");

        String other = "ci-" + UUID.randomUUID() + "@example.test";
        mvc.perform(post("/api/v1/staff/booking-clients").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Ana\",\"email\":\"" + other + "\",\"identityDocument\":\"12-34\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_IDENTITY_DOCUMENT"));
        Long rejected = transactions.execute(status -> entities.createQuery(
                "select count(u) from User u where u.emailAccess = :email", Long.class)
                .setParameter("email", other).getSingleResult());
        assertThat(rejected).isZero();

        var withoutDocument = bookingClients.create(new BookingClient.NewClient("Sin", "Cédula", null,
                "ci-" + UUID.randomUUID() + "@example.test", null));
        String missing = transactions.execute(status -> entities.find(Client.class, withoutDocument.id()).getIdentityDocument());
        assertThat(missing).isNull();
    }

    @Test void staffRegistersWithoutWebAccountAndRetriesWithoutDuplicatingPaymentOrAudit() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 8, 8, 10, 0));
        UUID actor = registrationAdmin();
        var localPhone = "09" + java.util.concurrent.ThreadLocalRandom.current().nextInt(1_000_000, 10_000_000);
        var phone = "598" + localPhone.substring(1);
        var data = new BookingClient.NewClient("Verónica", "Prueba", localPhone, null, null);
        var client = bookingClients.create(data);
        assertThat(bookingClients.search(phone)).extracting(BookingClient::id).contains(client.id());
        var duplicate = new BookingClient.NewClient("Verónica", "Prueba", "+" + phone, null, null);
        assertThatThrownBy(() -> bookingClients.create(duplicate)).isInstanceOfSatisfying(ConflictException.class,
                error -> assertThat(error.getCode()).isEqualTo("CLIENT_ALREADY_EXISTS"));
        var customerToken = transactions.execute(status ->
                jwt.generateToken(entities.find(Client.class, fixture.clientId()).getUser()));
        mvc.perform(get("/api/v1/staff/booking-clients").param("query", phone)
                .header("Authorization", "Bearer " + customerToken)).andExpect(status().isForbidden());

        var preview = manualBookings.preview(actor, client.id(), fixture.offeringId(), fixture.startsAt());
        var request = new StaffBookingRegistration.Request(client.id(), fixture.offeringId(), fixture.startsAt(),
                preview.conditionsVersion(), UUID.randomUUID(), true);
        var result = manualBookings.register(actor, request);
        assertThat(manualBookings.register(actor, request)).isEqualTo(result);
        assertThat(result.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(result.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(result.bookingId())).singleElement()
                .satisfies(payment -> assertThat(payment.getAmount()).isEqualByComparingTo("200.00"));
        assertThat(auditLogs.findAll()).filteredOn(log -> log.getEntityId().equals(result.bookingId()))
                .singleElement().satisfies(log -> {
                    assertThat(log.getEntity()).isEqualTo("Booking:REGISTER_BY_STAFF");
                    assertThat(log.getActorUser().getId()).isEqualTo(actor);
                    assertThat(log.getOccurredAt()).isNotNull();
                });
    }

    @Test void webAndStaffRequestsCompetingForOneSlotProduceOnlyOneBooking() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 8, 9, 10, 0));
        UUID actor = registrationAdmin();
        UUID manualClient = newClient();
        var preview = manualBookings.preview(actor, manualClient, fixture.offeringId(), fixture.startsAt());
        var request = new StaffBookingRegistration.Request(manualClient, fixture.offeringId(), fixture.startsAt(),
                preview.conditionsVersion(), UUID.randomUUID(), true);
        var webRequest = command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID());
        var gate = new CountDownLatch(1);
        long before = bookings.count();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var manual = executor.submit(() -> registerWhenReleased(gate, () -> manualBookings.register(actor, request)));
            var web = executor.submit(() -> registerWhenReleased(gate, () -> requests.request(webRequest)));
            gate.countDown();
            assertThat(List.of(manual.get(10, TimeUnit.SECONDS), web.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("CREATED", "SLOT_UNAVAILABLE");
        }
        assertThat(bookings.count()).isEqualTo(before + 1);
    }

    @Test void staffRegistrationRollsBackBookingAndReceiptWhenAuditFails() {
        var fixture = fixture(LocalDateTime.of(2035, 8, 10, 10, 0));
        UUID actor = registrationAdmin();
        var client = bookingClients.create(new BookingClient.NewClient("Ana", null, null,
                "client-" + UUID.randomUUID() + "@example.test", null));
        var preview = manualBookings.preview(actor, client.id(), fixture.offeringId(), fixture.startsAt());
        var request = new StaffBookingRegistration.Request(client.id(), fixture.offeringId(), fixture.startsAt(),
                preview.conditionsVersion(), UUID.randomUUID(), true);
        long bookingsBefore = bookings.count();
        long paymentsBefore = payments.count();
        doThrow(new IllegalStateException("Falla de auditoría simulada")).when(auditLogs)
                .save(argThat(log -> "Booking:REGISTER_BY_STAFF".equals(log.getEntity())));

        assertThatThrownBy(() -> manualBookings.register(actor, request))
                .isInstanceOf(IllegalStateException.class);
        assertThat(bookings.count()).isEqualTo(bookingsBefore);
        assertThat(payments.count()).isEqualTo(paymentsBefore);
        assertThat(bookingClients.search(client.email())).extracting(BookingClient::id).contains(client.id());
        assertThat(manualBookings.starts(actor, fixture.offeringId(), fixture.startsAt().toLocalDate()))
                .contains(fixture.startsAt());
    }

    private UUID registrationAdmin() {
        return transactions.execute(status -> {
            var admin = User.createAdministrativeUser("registration-" + UUID.randomUUID() + "@example.test", null, Role.ADMIN);
            entities.persist(admin);
            return admin.getId();
        });
    }

    private static String registerWhenReleased(CountDownLatch gate, Runnable registration) throws InterruptedException {
        if (!gate.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("No se inició la prueba concurrente");
        try {
            registration.run();
            return "CREATED";
        } catch (ConflictException exception) {
            return exception.getCode();
        }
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

    @Test void mercadoPagoUsesAgreedFullPriceAndReusesTheSameRemoteOrder() {
        var fixture = fixture(LocalDateTime.of(2035, 6, 18, 10, 0));
        long before = bookings.count();
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        assertThat(created.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(bookings.count()).isEqualTo(before + 1);
        UUID owner = transactions.execute(status ->
                entities.find(Client.class, fixture.clientId()).getUser().getId());
        when(mercadoPagoClient.create(any())).thenReturn(
                new MercadoPagoOrdersClient.CreatedOrder(
                        "ORDTST-" + created.bookingId(),
                        "https://www.mercadopago.com.uy/checkout/test"));

        var checkout = mercadoPagoCheckouts.start(owner, created.bookingId());
        var retry = mercadoPagoCheckouts.start(owner, created.bookingId());

        assertThat(retry).isEqualTo(checkout);
        assertThat(checkout.amount()).isEqualByComparingTo(new BigDecimal("1000.00"));
        assertThat(payments.existsByBookingId(created.bookingId())).isTrue();
        assertThat(mercadoPagoOrders.findFirstByBookingIdOrderByAttemptNumberDesc(created.bookingId())).isPresent();
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);
        verify(mercadoPagoClient, times(1)).create(argThat(order ->
                order.requestBody().contains("\"total_amount\":\"1000.00\"")
                        && order.requestBody().contains("\"external_reference\":\"" + created.bookingId() + "\"")));
    }

    @Test void mercadoPagoCheckoutChargesOnlyTheChosenDeposit() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 10, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        var created = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.MERCADO_PAGO, UUID.randomUUID(), PaymentChoice.DEPOSIT, policy.version()));
        String orderId = prepareCheckout(fixture, created.bookingId());
        verify(mercadoPagoClient).create(argThat(order -> order.requestBody().contains("\"total_amount\":\"200.00\"")));
        transactions.executeWithoutResult(status -> {
            var order = mercadoPagoOrders.findFirstByBookingIdOrderByAttemptNumberDesc(created.bookingId()).orElseThrow();
            assertThat(order.getPayment().getPurpose()).isEqualTo(com.gestionesteticaintegral.domain.PaymentPurpose.DEPOSIT);
        });
        when(mercadoPagoClient.get(orderId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                orderId, created.bookingId().toString(), "UYU", new BigDecimal("200"), new BigDecimal("200"),
                "processed", "accredited", "seller-test-123", "application-test-456"));
        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(created.bookingId())).hasSize(1);
    }

    @Test void mercadoPagoReceivesTheBuyerAndWhatIsChargedInEachAttempt() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 11, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        var registeredAt = transactions.execute(status -> {
            var client = entities.find(Client.class, fixture.clientId());
            client.changeIdentityDocument("12345678");
            var identity = com.gestionesteticaintegral.domain.AccessIdentity.forLocal(client.getUser(),
                    client.getUser().getEmailAccess(), "synthetic-hash");
            entities.persist(identity);
            entities.flush();
            return identity.getCreatedAt();
        });
        UUID owner = transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
        var deposit = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.MERCADO_PAGO, UUID.randomUUID(), PaymentChoice.DEPOSIT, policy.version()));
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                "ORDTST-BUYER", "https://www.mercadopago.com.uy/checkout/test"));
        mercadoPagoCheckouts.start(owner, deposit.bookingId());

        var sent = org.mockito.ArgumentCaptor.forClass(MercadoPagoOrdersClient.CreateOrder.class);
        verify(mercadoPagoClient).create(sent.capture());
        var body = sent.getValue().requestBody();
        String email = transactions.execute(status ->
                entities.find(Client.class, fixture.clientId()).getUser().getEmailAccess());
        String registered = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
                .format(registeredAt.atZone(agendaClock.getZone()));
        assertThat(body).contains("\"description\":\"Seña – Tratamiento de prueba\"", "\"total_amount\":\"200.00\"",
                "\"external_code\":\"" + fixture.treatmentId() + "\"", "\"email\":\"" + email + "\"",
                "\"first_name\":\"Cliente\"", "\"number\":\"12345678\"",
                "\"payer.registration_date\":\"" + registered + "\"");
        // Lo enviado es exactamente lo guardado con el intento.
        String stored = transactions.execute(status -> mercadoPagoOrders
                .findFirstByBookingIdOrderByAttemptNumberDesc(deposit.bookingId()).orElseThrow().getRequestBody());
        assertThat(stored).isEqualTo(body);
        assertThat(MercadoPagoCheckoutService.describe(com.gestionesteticaintegral.domain.PaymentPurpose.FULL, "Facial"))
                .isEqualTo("Pago total – Facial");
    }

    @Test void mercadoPagoBuyerWithoutWebAccessHasNoRegistrationDate() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 12, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        UUID owner = transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                "ORDTST-NOACCESS", "https://www.mercadopago.com.uy/checkout/test"));
        mercadoPagoCheckouts.start(owner, created.bookingId());
        verify(mercadoPagoClient).create(argThat(order -> order.requestBody().contains("\"description\":\"Pago total – Tratamiento de prueba\"")
                && !order.requestBody().contains("registration_date") && !order.requestBody().contains("identification")));
    }

    @Test void failedRemoteCreationCanRetryWithoutAnotherLocalPayment() {
        var fixture = fixture(LocalDateTime.of(2035, 6, 23, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        UUID owner = transactions.execute(status ->
                entities.find(Client.class, fixture.clientId()).getUser().getId());
        when(mercadoPagoClient.create(any()))
                .thenThrow(new MercadoPagoCommunicationException("Falla temporal"))
                .thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                        "ORDTST-" + created.bookingId(),
                        "https://www.mercadopago.com.uy/checkout/retry"));

        assertThatThrownBy(() -> mercadoPagoCheckouts.start(owner, created.bookingId()))
                .isInstanceOf(MercadoPagoCommunicationException.class);
        UUID firstKey = mercadoPagoOrders.findFirstByBookingIdOrderByAttemptNumberDesc(created.bookingId())
                .orElseThrow().getIdempotencyKey();
        var retry = mercadoPagoCheckouts.start(owner, created.bookingId());

        assertThat(retry.orderId()).isEqualTo("ORDTST-" + created.bookingId());
        assertThat(mercadoPagoOrders.findFirstByBookingIdOrderByAttemptNumberDesc(created.bookingId())
                .orElseThrow().getIdempotencyKey()).isEqualTo(firstKey);
        verify(mercadoPagoClient, times(2)).create(argThat(order ->
                order.idempotencyKey().equals(firstKey)));
        assertThat(payments.existsByBookingId(created.bookingId())).isTrue();
    }

    @Test void definitiveRejectionAllowsANewAttemptWithoutExtendingTheHold() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 11, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var owner = ownerOf(fixture);
        var firstId = prepareCheckout(fixture, created.bookingId());
        var firstKey = mercadoPagoOrders.findFirstByBookingIdOrderByAttemptNumberDesc(created.bookingId())
                .orElseThrow().getIdempotencyKey();
        when(mercadoPagoClient.get(firstId)).thenReturn(snapshot(firstId, created.bookingId(), "failed", "rejected", "0.00"));
        mercadoPagoWebhooks.process(firstId);
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                "SECOND-" + created.bookingId(), "https://www.mercadopago.com.uy/checkout/second"));
        var second = mercadoPagoCheckouts.start(owner, created.bookingId());
        var history = mercadoPagoCheckouts.history(owner, created.bookingId());
        assertThat(history.attempts()).hasSize(2);
        assertThat(history.attempts().get(0).status()).isEqualTo(com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus.CHECKOUT_READY);
        assertThat(history.attempts().get(1).status()).isEqualTo(com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus.REJECTED);
        assertThat(mercadoPagoOrders.findFirstByBookingIdOrderByAttemptNumberDesc(created.bookingId())
                .orElseThrow().getIdempotencyKey()).isNotEqualTo(firstKey);
        assertThat(second.heldUntil()).isEqualTo(created.heldUntil());
        assertThat(mercadoPagoCheckouts.start(owner, created.bookingId())).isEqualTo(second);
        when(mercadoPagoClient.get(second.orderId())).thenReturn(snapshot(second.orderId(), created.bookingId(),
                "processed", "accredited", "1000.00"));
        assertThat(mercadoPagoWebhooks.process(second.orderId())).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        assertThat(mercadoPagoWebhooks.process(firstId)).isEqualTo(MercadoPagoWebhookService.Outcome.IGNORED);
        assertThat(mercadoPagoCheckouts.history(owner, created.bookingId()).canContinue()).isFalse();
        assertThatThrownBy(() -> mercadoPagoCheckouts.start(owner, created.bookingId()))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ConflictException.class);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(created.bookingId()).stream()
                .filter(payment -> payment.getStatus() == PaymentStatus.APPROVED)).hasSize(1);
    }

    @Test void processingAttemptBlocksNewCheckoutAndKeepsItsHistory() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 12, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(), "processing", "pending", "0.00"));
        mercadoPagoWebhooks.process(orderId);
        var history = mercadoPagoCheckouts.history(ownerOf(fixture), created.bookingId());
        assertThat(history.canContinue()).isFalse();
        assertThat(history.attempts().getFirst().status()).isEqualTo(com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus.PROCESSING);
        assertThatThrownBy(() -> mercadoPagoCheckouts.start(ownerOf(fixture), created.bookingId()))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ConflictException.class)
                .hasMessageContaining("procesamiento");
        verify(mercadoPagoClient, times(1)).create(any());
    }

    @Test void technicalRetryKeepsTheExactRequestEvenIfTheCatalogChanges() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 13, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        List<MercadoPagoOrdersClient.CreateOrder> sent = new ArrayList<>();
        when(mercadoPagoClient.create(any())).thenAnswer(invocation -> {
            sent.add(invocation.getArgument(0));
            if (sent.size() == 1) throw new MercadoPagoCommunicationException("Timeout");
            return new MercadoPagoOrdersClient.CreatedOrder("RECOVER-" + created.bookingId(),
                    "https://www.mercadopago.com.uy/checkout/recover");
        });
        assertThatThrownBy(() -> mercadoPagoCheckouts.start(ownerOf(fixture), created.bookingId()))
                .isInstanceOf(MercadoPagoCommunicationException.class);
        assertThat(mercadoPagoCheckouts.history(ownerOf(fixture), created.bookingId()).attempts().getFirst().status())
                .isEqualTo(com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus.OUTCOME_UNKNOWN);
        transactions.executeWithoutResult(status -> {
            var treatment = entities.find(TreatmentService.class, fixture.treatmentId());
            treatment.updateDetails("Otro concepto", 60, new BigDecimal("1500"), new BigDecimal("300"));
        });
        mercadoPagoCheckouts.start(ownerOf(fixture), created.bookingId());
        assertThat(sent.get(1)).isEqualTo(sent.get(0));
        assertThat(mercadoPagoCheckouts.history(ownerOf(fixture), created.bookingId()).attempts()).hasSize(1);
    }

    @Test void paymentHistoryIsPrivateAndCannotStartOrReadAnotherClientsPayment() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 7, 14, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        assertThatThrownBy(() -> mercadoPagoCheckouts.history(UUID.randomUUID(), created.bookingId()))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ResourceNotFoundException.class);
        assertThatThrownBy(() -> mercadoPagoCheckouts.start(UUID.randomUUID(), created.bookingId()))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ResourceNotFoundException.class);
        mvc.perform(get("/api/v1/bookings/" + created.bookingId() + "/mercado-pago/attempts"))
                .andExpect(status().isUnauthorized());
        verify(mercadoPagoClient, never()).create(any());
    }

    @Test void concurrentCheckoutRequestsReuseOneAttemptAndOneIdempotencyKey() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 7, 15, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var owner = ownerOf(fixture);
        var entered = new CountDownLatch(2);
        var keys = new java.util.concurrent.ConcurrentLinkedQueue<UUID>();
        when(mercadoPagoClient.create(any())).thenAnswer(invocation -> {
            MercadoPagoOrdersClient.CreateOrder request = invocation.getArgument(0);
            keys.add(request.idempotencyKey());
            entered.countDown();
            if (!entered.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent call timed out");
            return new MercadoPagoOrdersClient.CreatedOrder("CONCURRENT-" + created.bookingId(),
                    "https://www.mercadopago.com.uy/checkout/concurrent");
        });
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> mercadoPagoCheckouts.start(owner, created.bookingId()));
            var second = executor.submit(() -> mercadoPagoCheckouts.start(owner, created.bookingId()));
            assertThat(first.get(15, TimeUnit.SECONDS)).isEqualTo(second.get(15, TimeUnit.SECONDS));
        }
        assertThat(keys).hasSize(2);
        assertThat(keys.stream().distinct()).hasSize(1);
        assertThat(mercadoPagoCheckouts.history(owner, created.bookingId()).attempts()).hasSize(1);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(created.bookingId())).hasSize(1);
    }

    @Test void failureToPersistTheAttemptRollsBackBeforeCallingTheProvider() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 16, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        doThrow(new DataIntegrityViolationException("Simulated persistence error"))
                .when(mercadoPagoOrders).saveAndFlush(any(com.gestionesteticaintegral.domain.MercadoPagoOrder.class));
        try {
            assertThatThrownBy(() -> mercadoPagoCheckouts.start(ownerOf(fixture), created.bookingId()))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally { reset(mercadoPagoOrders); }
        verify(mercadoPagoClient, never()).create(any());
        assertThat(mercadoPagoCheckouts.history(ownerOf(fixture), created.bookingId()).attempts()).isEmpty();
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(created.bookingId())).isEmpty();
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test void verifiedCancellationAllowsRetryButNeverAfterTheOriginalHold() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 17, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(), "canceled", "canceled", "0.00"));
        mercadoPagoWebhooks.process(orderId);
        var history = mercadoPagoCheckouts.history(ownerOf(fixture), created.bookingId());
        assertThat(history.attempts().getFirst().status()).isEqualTo(com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus.CANCELLED);
        assertThat(history.canContinue()).isTrue();
        expireHold(created.bookingId());
        assertThat(mercadoPagoCheckouts.history(ownerOf(fixture), created.bookingId()).canContinue()).isFalse();
        assertThatThrownBy(() -> mercadoPagoCheckouts.start(ownerOf(fixture), created.bookingId()))
                .isInstanceOf(ConflictException.class);
        verify(mercadoPagoClient, times(1)).create(any());
    }

    @Test void approvedPaymentSurvivesFailedConfirmationAndDurableRecoveryDoesNotChargeAgain() {
        var fixture = fixture(LocalDateTime.of(2035, 8, 1, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var externalId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(externalId)).thenReturn(snapshot(externalId, created.bookingId(), "processed", "accredited", "1000.00"));
        doThrow(new IllegalStateException("CU46 temporary failure")).when(confirmations).continueApprovedOnlinePayment(created.bookingId());
        try {
            assertThat(mercadoPagoWebhooks.process(externalId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        } finally { reset(confirmations); }
        var order = mercadoPagoOrders.findByExternalOrderId(externalId).orElseThrow();
        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(details.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(details.paymentContinuationStatus()).isEqualTo(com.gestionesteticaintegral.domain.PaymentContinuationStatus.PENDING);
        var task = continuationTasks.findByOrderId(order.getId()).orElseThrow();
        assertThat(task.getAttempts()).isEqualTo(1);
        assertThat(task.getLastError()).isNotBlank();
        transactions.executeWithoutResult(status -> {
            var stored = continuationTasks.findById(task.getId()).orElseThrow();
            ReflectionTestUtils.setField(stored, "nextAttemptAt", LocalDateTime.now(agendaClock).minusSeconds(1));
        });
        // Utiliza el mismo procesamiento de la cola persistente que tras un reinicio, sin consultar la pasarela.
        continuationWorker.processDue();
        notificationWorker.processDue();
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(continuationTasks.findById(task.getId()).orElseThrow().getStatus())
                .isEqualTo(com.gestionesteticaintegral.domain.PaymentContinuationStatus.CONFIRMED);
        verify(mercadoPagoClient, times(1)).get(externalId);
        verify(mercadoPagoClient, times(1)).create(any());
    }

    @Test void failedFinancialPersistenceNeverExecutesCU46AndCanBeReprocessed() {
        var fixture = fixture(LocalDateTime.of(2035, 8, 2, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var externalId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(externalId)).thenReturn(snapshot(externalId, created.bookingId(), "processed", "accredited", "1000.00"));
        doThrow(new DataIntegrityViolationException("Cannot persist continuation"))
                .when(continuationTasks).save(any(com.gestionesteticaintegral.domain.OnlinePaymentContinuation.class));
        try {
            assertThat(mercadoPagoWebhooks.process(externalId)).isEqualTo(MercadoPagoWebhookService.Outcome.RETRY_LATER);
        } finally { reset(continuationTasks); }
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).paymentStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(confirmations, never()).continueApprovedOnlinePayment(any());
        assertThat(verificationHistory.findByExternalOrderId(externalId, org.springframework.data.domain.PageRequest.of(0, 50))
                .stream().map(value -> value.getResult())).contains("PERSISTENCE_ERROR");
        assertThat(mercadoPagoWebhooks.process(externalId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test void concurrentWebhooksApproveAndContinueExactlyOnce() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 8, 3, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var externalId = prepareCheckout(fixture, created.bookingId());
        var both = new CountDownLatch(2);
        when(mercadoPagoClient.get(externalId)).thenAnswer(invocation -> {
            both.countDown();
            if (!both.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Webhook overlap timeout");
            return snapshot(externalId, created.bookingId(), "processed", "accredited", "1000.00");
        });
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> mercadoPagoWebhooks.process(externalId));
            var second = executor.submit(() -> mercadoPagoWebhooks.process(externalId));
            assertThat(List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(MercadoPagoWebhookService.Outcome.APPLIED, MercadoPagoWebhookService.Outcome.IGNORED);
        }
        var order = mercadoPagoOrders.findByExternalOrderId(externalId).orElseThrow();
        assertThat(continuationTasks.findByOrderId(order.getId()).orElseThrow().getAttempts()).isEqualTo(1);
        assertThat(auditLogs.findAll().stream().filter(log -> created.bookingId().equals(log.getEntityId())
                && "Booking:CONFIRM".equals(log.getEntity()))).hasSize(1);
        assertThat(noticeTasks.findAll().stream().filter(task -> task.getOrder().getId().equals(order.getId())))
                .hasSize(2).allMatch(task -> task.isCompleted());
    }

    @Test void approvedPaymentForCancelledBookingIsPreservedForAdministrativeResolution() {
        var fixture = fixture(LocalDateTime.of(2035, 8, 4, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var externalId = prepareCheckout(fixture, created.bookingId());
        transactions.executeWithoutResult(status -> bookings.findById(created.bookingId()).orElseThrow()
                .cancelByBusiness(LocalDateTime.now(agendaClock), "Cancelled before confirmation"));
        when(mercadoPagoClient.get(externalId)).thenReturn(snapshot(externalId, created.bookingId(), "processed", "accredited", "1000.00"));
        assertThat(mercadoPagoWebhooks.process(externalId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(details.status()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
        assertThat(details.paymentContinuationStatus()).isEqualTo(com.gestionesteticaintegral.domain.PaymentContinuationStatus.REVIEW);
    }

    @Test void invalidCommunicationAndMismatchedCurrencyHavePersistentReviewEvidence() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 8, 5, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var externalId = prepareCheckout(fixture, created.bookingId());
        mvc.perform(post("/api/v1/webhooks/mercado-pago/orders").queryParam("data.id", externalId)
                .queryParam("type", "order").contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"order\",\"data\":{\"id\":\"" + externalId + "\"}}"))
                .andExpect(status().isUnauthorized());
        when(mercadoPagoClient.get(externalId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                externalId, created.bookingId().toString(), "USD", new BigDecimal("1000"), new BigDecimal("1000"),
                "processed", "accredited", "seller-test-123", "application-test-456"));
        assertThat(mercadoPagoWebhooks.process(externalId)).isEqualTo(MercadoPagoWebhookService.Outcome.INVALID);
        var results = verificationHistory.findByExternalOrderId(externalId, org.springframework.data.domain.PageRequest.of(0, 50));
        assertThat(results.stream().map(row -> row.getResult())).contains("INVALID_COMMUNICATION", "DISCREPANCY");
        assertThat(results).allMatch(row -> row.isReviewRequired());
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).paymentStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(confirmations, never()).continueApprovedOnlinePayment(any());
    }

    @Test void latePaymentAndNewReservationCannotBothAcquireTheSameSlot() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 8, 6, 10, 0));
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var externalId = prepareCheckout(fixture, created.bookingId());
        expireHold(created.bookingId()); holdExpiration.expireDueHolds();
        var anotherClient = newClient();
        when(mercadoPagoClient.get(externalId)).thenReturn(snapshot(externalId, created.bookingId(), "processed", "accredited", "1000.00"));
        var start = new CountDownLatch(1);
        BookingRequestResult replacement;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var payment = executor.submit(() -> { start.await(); return mercadoPagoWebhooks.process(externalId); });
            var reservation = executor.submit(() -> {
                start.await();
                try { return requests.request(new BookingRequestCommand(anotherClient, fixture.offeringId(),
                        fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID())); }
                catch (ConflictException occupied) { return null; }
            });
            start.countDown();
            assertThat(payment.get(20, TimeUnit.SECONDS)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
            replacement = reservation.get(20, TimeUnit.SECONDS);
        }
        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        if (replacement == null) {
            assertThat(details.status()).isEqualTo(BookingStatus.CONFIRMED);
            assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
        } else {
            assertThat(details.status()).isEqualTo(BookingStatus.EXPIRED);
            assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
            assertThat(bookings.findById(replacement.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
        }
    }

    @Test void processingReviewAndContinuationRetryAreRestrictedToAdministrators() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 8, 7, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var externalId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(externalId)).thenReturn(snapshot(externalId, created.bookingId(), "processed", "accredited", "1000.00"));
        doThrow(new IllegalStateException("Temporary confirmation failure")).when(confirmations).continueApprovedOnlinePayment(created.bookingId());
        try { mercadoPagoWebhooks.process(externalId); } finally { reset(confirmations); }
        var order = mercadoPagoOrders.findByExternalOrderId(externalId).orElseThrow();
        var task = continuationTasks.findByOrderId(order.getId()).orElseThrow();
        var tokens = transactions.execute(status -> {
            var admin = User.createAdministrativeUser("processing-admin-" + UUID.randomUUID() + "@example.test", null, Role.ADMIN);
            entities.persist(admin); entities.flush();
            return List.of(jwt.generateToken(entities.find(Client.class, fixture.clientId()).getUser()), jwt.generateToken(admin));
        });
        var endpoint = "/api/v1/admin/mercado-pago/continuations/" + task.getId() + "/retry";
        mvc.perform(get("/api/v1/admin/mercado-pago/verifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/mercado-pago/continuations").header("Authorization", "Bearer " + tokens.get(0)))
                .andExpect(status().isForbidden());
        mvc.perform(post(endpoint).header("Authorization", "Bearer " + tokens.get(0))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/mercado-pago/continuations").header("Authorization", "Bearer " + tokens.get(1)))
                .andExpect(status().isOk());
        mvc.perform(post(endpoint).header("Authorization", "Bearer " + tokens.get(1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        verify(mercadoPagoClient, times(1)).get(externalId);
    }

    @Test void signedWebhookConfirmsOnlyAfterAuthoritativeOrderCheckAndIgnoresDuplicates() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 7, 2, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = "ORDTST-" + created.bookingId();
        UUID owner = ownerOf(fixture);
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                orderId, "https://www.mercadopago.com.uy/checkout/test"));
        mercadoPagoCheckouts.start(owner, created.bookingId());
        assertThat(bookingQueries.mineById(owner, created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);

        String body = "{\"type\":\"order\",\"data\":{\"id\":\"" + orderId + "\"}}";
        mvc.perform(post("/api/v1/webhooks/mercado-pago/orders")
                        .param("type", "order").param("data.id", orderId)
                        .header("x-request-id", "bad-signature")
                        .header("x-signature", "ts=0,v1=0")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        verify(mercadoPagoClient, never()).get(any());
        assertThat(bookingQueries.mineById(owner, created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);

        String inconsistentBody = "{\"type\":\"order\",\"data\":{\"id\":\"another-order\"}}";
        notifyOrder(orderId, inconsistentBody).andExpect(status().isUnprocessableEntity());
        verify(mercadoPagoClient, never()).get(any());

        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(),
                "processing", "pending", "0.00"));
        notifyOrder(orderId, body).andExpect(status().isOk());
        assertThat(bookingQueries.mineById(owner, created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);

        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(),
                "processed", "accredited", "1000.00"));
        notifyOrder(orderId, body).andExpect(status().isOk());
        notifyOrder(orderId, body).andExpect(status().isOk());
        var details = bookingQueries.mineById(owner, created.bookingId());
        assertThat(details.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(created.bookingId())).hasSize(1);
    }

    @Test void rejectedOrderPreservesTheOriginalHoldAndShowsThePaymentReason() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 3, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(),
                "failed", "rejected", "0.00"));

        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(details.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(details.heldUntil()).isEqualTo(created.heldUntil());
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(details.paymentStatusReason()).contains("failed");
        assertThat(agenda.isAvailable(fixture.offeringId(), fixture.startsAt(),
                fixture.startsAt().plusMinutes(60))).isFalse();
        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.IGNORED);
    }

    @Test void approvedPaymentAfterHoldExpiryConfirmsWhenTheSlotIsStillFree() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 4, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        expireHold(created.bookingId());
        holdExpiration.expireDueHolds();
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.EXPIRED);
        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(),
                "processed", "accredited", "1000.00"));

        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(details.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(latePaymentIncidents.findAll().stream()
                .noneMatch(incident -> incident.getBooking().getId().equals(created.bookingId()))).isTrue();
    }

    @Test void lateApprovedPaymentWithOccupiedSlotCreatesOneIncidentAndAdminNotice() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 5, 10, 0));
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        transactions.execute(status -> {
            entities.persist(User.createAdministrativeUser(
                    "admin-" + UUID.randomUUID() + "@example.test", "+59899123456", Role.ADMIN));
            return null;
        });
        expireHold(created.bookingId());
        holdExpiration.expireDueHolds();
        var replacement = requests.request(new BookingRequestCommand(
                newClient(), fixture.offeringId(), fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID()));
        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(),
                "processed", "accredited", "1000.00"));

        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.IGNORED);
        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(details.status()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
        assertThat(latePaymentIncidents.findAll().stream()
                .filter(incident -> incident.getBooking().getId().equals(created.bookingId()))).hasSize(1);
        assertThat(notifications.findAll().stream()
                .filter(notification -> "LATE_APPROVED_PAYMENT".equals(notification.getEventType())
                        && notification.getBooking().getId().equals(created.bookingId()))).hasSize(1);
        assertThat(bookings.findById(replacement.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
    }

    @Test void notificationFailureDoesNotRollBackThePaymentAndReconciliationRetriesTheNotice() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 12, 10, 0));
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        transactions.execute(status -> {
            entities.persist(User.createAdministrativeUser(
                    "rollback-admin-" + UUID.randomUUID() + "@example.test", "+59899123457", Role.ADMIN));
            return null;
        });
        expireHold(created.bookingId());
        holdExpiration.expireDueHolds();
        requests.request(new BookingRequestCommand(
                newClient(), fixture.offeringId(), fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID()));
        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(),
                "processed", "accredited", "1000.00"));
        doThrow(new IllegalStateException("notification persistence failed"))
                .when(notifications).save(any(Notification.class));

        try {
            assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        } finally {
            reset(notifications);
        }

        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(details.status()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
        assertThat(latePaymentIncidents.findAll().stream()
                .anyMatch(incident -> incident.getBooking().getId().equals(created.bookingId()))).isTrue();
        assertThat(notifications.findAll().stream()
                .noneMatch(notification -> notification.getBooking() != null
                        && notification.getBooking().getId().equals(created.bookingId()))).isTrue();
        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.IGNORED);
        assertThat(notifications.findAll().stream().anyMatch(notification -> notification.getBooking() != null
                && notification.getBooking().getId().equals(created.bookingId()))).isTrue();
    }

    @Test void mismatchedOrderAmountNeverConfirmsTheBooking() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 6, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(orderId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                orderId, created.bookingId().toString(), "UYU", new BigDecimal("999.00"),
                new BigDecimal("999.00"), "processed", "accredited",
                "seller-test-123", "application-test-456"));

        assertThat(mercadoPagoWebhooks.process(orderId))
                .isEqualTo(MercadoPagoWebhookService.Outcome.INVALID);
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);

        when(mercadoPagoClient.get(orderId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                orderId, created.bookingId().toString(), "UYU", new BigDecimal("1000.00"),
                new BigDecimal("999.00"), "processed", "accredited",
                "seller-test-123", "application-test-456"));
        assertThat(mercadoPagoWebhooks.process(orderId))
                .isEqualTo(MercadoPagoWebhookService.Outcome.INVALID);
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);

        when(mercadoPagoClient.get(orderId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                orderId, UUID.randomUUID().toString(), "UYU", new BigDecimal("1000.00"),
                new BigDecimal("1000.00"), "processed", "accredited",
                "seller-test-123", "application-test-456"));
        assertThat(mercadoPagoWebhooks.process(orderId))
                .isEqualTo(MercadoPagoWebhookService.Outcome.INVALID);
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);

        when(mercadoPagoClient.get(orderId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                orderId, created.bookingId().toString(), "USD", new BigDecimal("1000.00"),
                new BigDecimal("1000.00"), "processed", "accredited",
                "seller-test-123", "application-test-456"));
        assertThat(mercadoPagoWebhooks.process(orderId))
                .isEqualTo(MercadoPagoWebhookService.Outcome.INVALID);
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test void mismatchedApplicationOrSellerNeverConfirmsTheBooking() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 7, 7, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(orderId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                orderId, created.bookingId().toString(), "UYU", new BigDecimal("1000.00"),
                new BigDecimal("1000.00"), "processed", "accredited",
                "another-seller", "another-application"));

        String body = "{\"type\":\"order\",\"data\":{\"id\":\"" + orderId + "\"}}";
        notifyOrder(orderId, body).andExpect(status().isUnprocessableEntity());
        var details = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(details.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test void temporaryOrderLookupFailureRequestsAWebhookRetry() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 8, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(orderId))
                .thenThrow(new MercadoPagoCommunicationException("Falla temporal"));

        assertThat(mercadoPagoWebhooks.process(orderId))
                .isEqualTo(MercadoPagoWebhookService.Outcome.RETRY_LATER);
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test void missingExpectedMercadoPagoIdentityRequestsRetryWithoutCallingTheApi() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 9, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        try {
            ReflectionTestUtils.setField(mercadoPagoWebhooks, "expectedApplicationId", "");
            assertThat(mercadoPagoWebhooks.process(orderId))
                    .isEqualTo(MercadoPagoWebhookService.Outcome.RETRY_LATER);
            verify(mercadoPagoClient, never()).get(orderId);
            assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status())
                    .isEqualTo(BookingStatus.PENDING_PAYMENT);
        } finally {
            ReflectionTestUtils.setField(mercadoPagoWebhooks, "expectedApplicationId", "application-test-456");
        }
    }

    @Test void onlyAnAdminCanReconcileAnOrderThroughTheAdministrativeEndpoint() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 7, 10, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID()));
        var orderId = prepareCheckout(fixture, created.bookingId());
        when(mercadoPagoClient.get(orderId)).thenReturn(snapshot(orderId, created.bookingId(),
                "processed", "accredited", "1000.00"));
        var tokens = transactions.execute(status -> {
            var owner = entities.find(Client.class, fixture.clientId()).getUser();
            var admin = User.createAdministrativeUser(
                    "reconciliation-admin-" + UUID.randomUUID() + "@example.test", null, Role.ADMIN);
            entities.persist(admin);
            entities.flush();
            return List.of(jwt.generateToken(owner), jwt.generateToken(admin));
        });
        var endpoint = "/api/v1/admin/mercado-pago/orders/" + orderId + "/reconcile";

        mvc.perform(post(endpoint).header("Authorization", "Bearer " + tokens.get(0)))
                .andExpect(status().isForbidden());
        mvc.perform(post(endpoint).header("Authorization", "Bearer " + tokens.get(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.outcome").value("APPLIED"));
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).status())
                .isEqualTo(BookingStatus.CONFIRMED);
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
        assertThat(bookingQueries.mineById(owner, created.bookingId()).serviceId())
                .isEqualTo(fixture.treatmentId());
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
                TransferProofSamples.png());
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
        transferReviews.approve(UUID.randomUUID(), receipt.proofId());
        assertThat(bookingQueries.mineById(owner, created.bookingId()).status())
                .isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test void transferProofsStayReadableByAuthorizedPeopleAfterReview(@TempDir java.nio.file.Path directory)
            throws Exception {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var approvedFixture = fixture(LocalDateTime.of(2035, 6, 27, 10, 0));
        var rejectedFixture = fixture(LocalDateTime.of(2035, 6, 27, 12, 0));
        var withoutProofFixture = fixture(LocalDateTime.of(2035, 6, 27, 14, 0));
        var approved = requests.request(command(approvedFixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        var rejected = requests.request(command(rejectedFixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        var withoutProof = requests.request(command(withoutProofFixture, PaymentMethod.BANK_TRANSFER,
                UUID.randomUUID()));
        byte[] approvedPng = TransferProofSamples.png();
        byte[] rejectedPdf = TransferProofSamples.pdf();
        var approvedProof = transferProofs.upload(ownerOf(approvedFixture), approved.bookingId(),
                new MockMultipartFile("file", "aprobado.png", "image/png", approvedPng)).proofId();
        var rejectedProof = transferProofs.upload(ownerOf(rejectedFixture), rejected.bookingId(),
                new MockMultipartFile("file", "rechazado.pdf", "application/pdf", rejectedPdf)).proofId();
        var collaborator = collaboratorOf(approvedFixture);
        var otherCollaborator = collaboratorOf(rejectedFixture);
        var admin = newAdmin();
        var adminToken = tokenOf(admin);
        var ownerToken = tokenOf(ownerOf(approvedFixture));
        var otherClientToken = tokenOf(ownerOf(rejectedFixture));
        var collaboratorToken = tokenOf(collaborator);
        var otherCollaboratorToken = tokenOf(otherCollaborator);

        var beforeReview = historyItem(admin, approved.bookingId());
        assertThat(beforeReview.proofId()).isEqualTo(approvedProof);
        assertThat(beforeReview.proofs()).extracting(TransferProofSummary::reviewStatus)
                .containsExactly(PaymentProofStatus.PENDING);
        transferReviews.approve(admin, approvedProof);
        transferReviews.reject(admin, rejectedProof, "El monto no coincide");

        // Revisadas: ya no hay comprobante por aprobar, pero se siguen listando con su estado.
        var approvedItem = historyItem(admin, approved.bookingId());
        assertThat(approvedItem.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(approvedItem.proofId()).isNull();
        assertThat(approvedItem.proofs()).singleElement().satisfies(proof -> {
            assertThat(proof.proofId()).isEqualTo(approvedProof);
            assertThat(proof.reviewStatus()).isEqualTo(PaymentProofStatus.ACCEPTED);
            assertThat(proof.submittedAt()).isNotNull();
            assertThat(proof.reviewedAt()).isNotNull();
        });
        var rejectedItem = historyItem(admin, rejected.bookingId());
        assertThat(rejectedItem.status()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(rejectedItem.proofs()).extracting(TransferProofSummary::proofId, TransferProofSummary::reviewStatus)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(rejectedProof, PaymentProofStatus.REJECTED));
        var withoutProofItem = historyItem(admin, withoutProof.bookingId());
        assertThat(withoutProofItem.proofId()).isNull();
        assertThat(withoutProofItem.proofs()).isEmpty();

        // El colaborador ve los comprobantes de su profesional y ninguna reserva de otro.
        var collaboratorHistory = staffBookings.history(collaborator, Role.COLLABORATOR, null);
        assertThat(collaboratorHistory).extracting(StaffBookingPending::bookingId)
                .containsExactly(approved.bookingId());
        assertThat(collaboratorHistory.getFirst().proofs()).extracting(TransferProofSummary::proofId)
                .containsExactly(approvedProof);
        assertThat(staffBookings.history(otherCollaborator, Role.COLLABORATOR, null))
                .extracting(StaffBookingPending::bookingId).doesNotContain(approved.bookingId());
        assertThat(staffBookings.history(admin, Role.ADMIN, approvedFixture.professionalId()))
                .extracting(StaffBookingPending::bookingId).containsExactly(approved.bookingId());
        assertThat(staffBookings.pending(admin, Role.ADMIN, null)).extracting(StaffBookingPending::proofId)
                .doesNotContain(approvedProof, rejectedProof);
        assertThat(transferReviews.pending()).extracting(TransferReviewPending::proofId)
                .doesNotContain(approvedProof, rejectedProof);
        assertThat(bookingQueries.mineById(ownerOf(approvedFixture), approved.bookingId()).transferProofs())
                .extracting(TransferProofSummary::proofId, TransferProofSummary::reviewStatus)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(approvedProof, PaymentProofStatus.ACCEPTED));
        assertThat(bookingQueries.mine(ownerOf(approvedFixture)))
                .extracting(BookingQueryDetails::transferProofs).containsOnlyNulls();

        // Metadatos por HTTP: sin la ruta interna del archivo.
        var detail = mvc.perform(get("/api/v1/bookings/" + approved.bookingId())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferProofs[0].proofId").value(approvedProof.toString()))
                .andExpect(jsonPath("$.transferProofs[0].reviewStatus").value("ACCEPTED"))
                .andReturn().getResponse().getContentAsString();
        var staffHistory = mvc.perform(get("/api/v1/staff/bookings")
                        .header("Authorization", "Bearer " + collaboratorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].proofs[0].proofId").value(approvedProof.toString()))
                .andReturn().getResponse().getContentAsString();
        assertThat(detail + staffHistory).doesNotContain(directory.getFileName().toString())
                .doesNotContain("fileReference");

        // Archivo compartido: ADMIN, dueña y colaborador asignado; a los ajenos, como si no existiera.
        String shared = "/api/v1/transfer-proofs/" + approvedProof + "/file";
        for (var token : List.of(adminToken, ownerToken, collaboratorToken)) {
            var response = mvc.perform(get(shared).header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk()).andReturn().getResponse();
            assertThat(response.getContentType()).isEqualTo("image/png");
            assertThat(response.getHeader("Content-Disposition"))
                    .isEqualTo("inline; filename=\"comprobante-" + approvedProof + ".png\"");
            assertThat(response.getContentAsByteArray()).isEqualTo(approvedPng);
        }
        var rejectedDownload = mvc.perform(get("/api/v1/transfer-proofs/" + rejectedProof + "/file")
                        .header("Authorization", "Bearer " + otherClientToken))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(rejectedDownload.getContentType()).isEqualTo("application/pdf");
        assertThat(rejectedDownload.getContentAsByteArray()).isEqualTo(rejectedPdf);
        for (var token : List.of(otherClientToken, otherCollaboratorToken)) {
            mvc.perform(get(shared).header("Authorization", "Bearer " + token))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Comprobante no encontrado"));
        }
        mvc.perform(get(shared)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/transfer-proofs/" + UUID.randomUUID() + "/file")
                .header("Authorization", "Bearer " + adminToken)).andExpect(status().isNotFound());

        // El endpoint de revisión y las acciones siguen siendo solo de ADMIN.
        String adminFile = "/api/v1/admin/transfers/" + approvedProof + "/file";
        var download = mvc.perform(get(adminFile).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(download.getContentType()).isEqualTo("image/png");
        assertThat(download.getContentAsByteArray()).isEqualTo(approvedPng);
        mvc.perform(get(adminFile)).andExpect(status().isUnauthorized());
        for (var token : List.of(ownerToken, collaboratorToken)) {
            mvc.perform(get(adminFile).header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/admin/transfers/" + approvedProof + "/reject")
                            .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }

        // Inmutable: la dueña no puede reemplazarlo ni borrarlo después de la confirmación.
        mvc.perform(multipart("/api/v1/bookings/" + approved.bookingId() + "/transfer-proof")
                        .file(new MockMultipartFile("file", "otro.png", "image/png", TransferProofSamples.png()))
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TRANSFER_PROOF_NOT_ALLOWED"));
        mvc.perform(delete(shared).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(put(shared).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isMethodNotAllowed());
        assertThat(historyItem(admin, approved.bookingId()).proofs()).extracting(TransferProofSummary::proofId)
                .containsExactly(approvedProof);
        assertThat(mvc.perform(get(shared).header("Authorization", "Bearer " + ownerToken))
                .andReturn().getResponse().getContentAsByteArray()).isEqualTo(approvedPng);
    }

    @Test void missingTransferProofFileIsReportedWithoutExposingItsLocation(@TempDir java.nio.file.Path directory)
            throws Exception {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var fixture = fixture(LocalDateTime.of(2035, 6, 28, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        var proofId = transferProofs.upload(ownerOf(fixture), created.bookingId(),
                new MockMultipartFile("file", "comprobante.png", "image/png", TransferProofSamples.png())).proofId();
        try (var files = java.nio.file.Files.list(directory)) {
            for (var file : files.toList()) java.nio.file.Files.delete(file);
        }

        var ownerRequest = get("/api/v1/transfer-proofs/" + proofId + "/file")
                .header("Authorization", "Bearer " + tokenOf(ownerOf(fixture)));
        var adminRequest = get("/api/v1/admin/transfers/" + proofId + "/file")
                .header("Authorization", "Bearer " + tokenOf(newAdmin()));
        for (var request : List.of(ownerRequest, adminRequest)) {
            var body = mvc.perform(request).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("PROOF_FILE_MISSING"))
                    .andExpect(jsonPath("$.detail").value("El archivo del comprobante no está disponible"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain(directory.getFileName().toString());
        }
        // Que falte el archivo no borra el registro: sigue listado para investigarlo.
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).transferProofs())
                .extracting(TransferProofSummary::proofId).containsExactly(proofId);
    }

    @Test void bookingWithSeveralProofsListsEachOneWithoutAcceptingNewUploads(@TempDir java.nio.file.Path directory)
            throws Exception {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var fixture = fixture(LocalDateTime.of(2035, 6, 29, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        byte[] olderPdf = {'%', 'P', 'D', 'F', '-', '1', '.', '7', 'v', '1'};
        byte[] currentPng = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 'v', '2'};
        // Registros históricos (el flujo actual ya no permite crear un segundo): se insertan directamente.
        var olderProof = storedProof(created.bookingId(), directory.resolve("historico.pdf"), olderPdf,
                LocalDateTime.of(2035, 6, 1, 9, 0), true);
        var currentProof = storedProof(created.bookingId(), directory.resolve("actual.png"), currentPng,
                LocalDateTime.of(2035, 6, 2, 9, 0), false);
        var ownerToken = tokenOf(ownerOf(fixture));

        // Con pagos ya registrados no se admite otra carga.
        mvc.perform(multipart("/api/v1/bookings/" + created.bookingId() + "/transfer-proof")
                        .file(new MockMultipartFile("file", "nuevo.png", "image/png", TransferProofSamples.png()))
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRANSFER_PROOF_EXISTS"));

        var item = historyItem(newAdmin(), created.bookingId());
        assertThat(item.proofs()).extracting(TransferProofSummary::proofId, TransferProofSummary::reviewStatus)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(olderProof, PaymentProofStatus.REJECTED),
                        org.assertj.core.groups.Tuple.tuple(currentProof, PaymentProofStatus.PENDING));
        assertThat(item.proofId()).isEqualTo(currentProof);
        assertThat(bookingQueries.mineById(ownerOf(fixture), created.bookingId()).transferProofs())
                .extracting(TransferProofSummary::proofId).containsExactly(olderProof, currentProof);
        assertThat(mvc.perform(get("/api/v1/transfer-proofs/" + olderProof + "/file")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).isEqualTo(olderPdf);
        assertThat(mvc.perform(get("/api/v1/transfer-proofs/" + currentProof + "/file")
                        .header("Authorization", "Bearer " + tokenOf(collaboratorOf(fixture))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).isEqualTo(currentPng);
    }

    private UUID storedProof(UUID bookingId, java.nio.file.Path file, byte[] content, LocalDateTime submittedAt,
            boolean rejected) throws java.io.IOException {
        java.nio.file.Files.write(file, content);
        return transactions.execute(status -> {
            var booking = entities.find(Booking.class, bookingId);
            var payment = com.gestionesteticaintegral.domain.Payment.forBooking(booking,
                    com.gestionesteticaintegral.domain.PaymentPurpose.DEPOSIT, booking.getRequestedPaymentAmount(),
                    submittedAt);
            payment.awaitTransferValidation();
            if (rejected) payment.reject("Comprobante ilegible");
            entities.persist(payment);
            var proof = new PaymentProof(payment, file.toString());
            if (rejected) proof.reject(submittedAt.plusHours(1));
            entities.persist(proof);
            entities.flush();
            return proof.getId();
        });
    }

    private StaffBookingPending historyItem(UUID admin, UUID bookingId) {
        return staffBookings.history(admin, Role.ADMIN, null).stream()
                .filter(item -> item.bookingId().equals(bookingId)).findFirst().orElseThrow();
    }

    private UUID collaboratorOf(Fixture fixture) {
        return transactions.execute(status -> entities.find(ProfessionalService.class,
                fixture.offeringId()).getProfessional().getUser().getId());
    }

    private UUID newAdmin() {
        return transactions.execute(status -> {
            var user = User.createAdministrativeUser("proof-admin-" + UUID.randomUUID() + "@example.test",
                    null, Role.ADMIN);
            entities.persist(user);
            entities.flush();
            return user.getId();
        });
    }

    private String tokenOf(UUID userId) {
        return transactions.execute(status -> jwt.generateToken(entities.find(User.class, userId)));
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
            treatment.configurePaymentConditions(new PaymentConditions(
                    PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, new BigDecimal("300.00"),
                    true, false, true, treatment.getCurrentPrice()));
            treatment.updateDetails(treatment.getName(), 60,
                    new BigDecimal("1500.00"), treatment.getCurrentDeposit());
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

    private UUID ownerOf(Fixture fixture) {
        return transactions.execute(status ->
                entities.find(Client.class, fixture.clientId()).getUser().getId());
    }

    private String prepareCheckout(Fixture fixture, UUID bookingId) {
        String orderId = "ORDTST-" + bookingId;
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                orderId, "https://www.mercadopago.com.uy/checkout/test"));
        mercadoPagoCheckouts.start(ownerOf(fixture), bookingId);
        return orderId;
    }

    private MercadoPagoOrdersClient.OrderSnapshot snapshot(String orderId, UUID bookingId,
            String status, String detail, String paidAmount) {
        return new MercadoPagoOrdersClient.OrderSnapshot(orderId, bookingId.toString(), "UYU",
                new BigDecimal("1000.00"), new BigDecimal(paidAmount), status, detail,
                "seller-test-123", "application-test-456");
    }

    private void expireHold(UUID bookingId) {
        transactions.execute(status -> {
            var booking = bookings.lockById(bookingId).orElseThrow();
            ReflectionTestUtils.setField(booking, "heldUntil", LocalDateTime.now(agendaClock).minusMinutes(1));
            return null;
        });
    }

    private ResultActions notifyOrder(String orderId, String body) throws Exception {
        String requestId = UUID.randomUUID().toString();
        String timestamp = Long.toString(Instant.now(agendaClock).toEpochMilli());
        String manifest = "id:" + orderId + ";request-id:" + requestId + ";ts:" + timestamp + ";";
        var mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(
                "integration-test-secret".getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
        String digest = java.util.HexFormat.of().formatHex(
                mac.doFinal(manifest.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return mvc.perform(post("/api/v1/webhooks/mercado-pago/orders")
                .param("type", "order").param("data.id", orderId)
                .header("x-request-id", requestId)
                .header("x-signature", "ts=" + timestamp + ",v1=" + digest)
                .contentType(MediaType.APPLICATION_JSON).content(body));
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
        holdExpiration.expireDueHolds();

        var expiredBooking = bookings.findById(overdue.bookingId()).orElseThrow();
        assertThat(expiredBooking.getStatus()).isEqualTo(BookingStatus.EXPIRED);
        // Conserva el vencimiento original para que una notificación tardía de Mercado Pago pueda
        // auditarse y conciliarse con la retención que efectivamente venció.
        assertThat(expiredBooking.getHeldUntil()).isNotNull();
        assertThat(expiredBooking.getHeldUntil()).isBeforeOrEqualTo(LocalDateTime.now(agendaClock));

        var activeBooking = bookings.findById(active.bookingId()).orElseThrow();
        assertThat(activeBooking.getStatus()).isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
        assertThat(activeBooking.getHeldUntil()).isNotNull();

        // CU44 paso 5: la liberación queda registrada en audit_logs
        assertThat(auditLogs.findByEntityId(overdue.bookingId())).singleElement().satisfies(log -> {
            assertThat(log.getEntity()).isEqualTo("Booking:EXPIRE");
            assertThat(log.getPreviousState()).isEqualTo("PENDING_CASH_APPROVAL");
            assertThat(log.getNewState()).isEqualTo("EXPIRED");
            assertThat(log.getActorUser()).isNull();
        });
        assertThat(auditLogs.findByEntityId(active.bookingId())).isEmpty();
    }

    @Test
    void oneFailingBookingDoesNotBlockTheOtherExpirations() {
        var badFixture = fixture(LocalDateTime.of(2035, 7, 24, 10, 0));
        allowCashWithoutDeposit(badFixture);
        var bad = requests.request(command(badFixture, PaymentMethod.CASH, UUID.randomUUID()));
        var goodFixture = fixture(LocalDateTime.of(2035, 7, 25, 10, 0));
        allowCashWithoutDeposit(goodFixture);
        var good = requests.request(command(goodFixture, PaymentMethod.CASH, UUID.randomUUID()));
        expireHold(bad.bookingId());
        expireHold(good.bookingId());
        doThrow(new IllegalStateException("simulated failure")).when(bookings).lockById(bad.bookingId());

        holdExpiration.expireDueHolds();

        assertThat(bookings.findById(bad.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
        assertThat(auditLogs.findByEntityId(bad.bookingId())).isEmpty();
        assertThat(bookings.findById(good.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.EXPIRED);
        assertThat(auditLogs.findByEntityId(good.bookingId())).hasSize(1);
    }

    @Test
    void expireDueHoldsNeverTouchesConfirmedBookings() {
        // A: retención vencida
        var fixture = fixture(LocalDateTime.of(2035, 7, 20, 10, 0));
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));
        staffBookings.approveCash(UUID.randomUUID(), Role.ADMIN, created.bookingId());

        expireHold(created.bookingId());
        holdExpiration.expireDueHolds();
        var booking = bookings.findById(created.bookingId()).orElseThrow();

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void cashApprovalIsAuditedOnceEvenIfRepeated() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 26, 10, 0));
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));

        staffBookings.approveCash(UUID.randomUUID(), Role.ADMIN, created.bookingId());
        staffBookings.approveCash(UUID.randomUUID(), Role.ADMIN, created.bookingId());

        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);

        // Issue #37: aceptar la solicitud de efectivo no acredita dinero ni crea un cobro.
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(created.bookingId())).isEmpty();
        var detail = bookingQueries.mineById(ownerOf(fixture), created.bookingId());
        assertThat(detail.paymentMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(detail.paymentStatus()).isNull();
        // CU46 paso 6: la confirmación queda registrada una sola vez (A3, RN6)
        assertThat(auditLogs.findByEntityId(created.bookingId())).singleElement().satisfies(log -> {
            assertThat(log.getEntity()).isEqualTo("Booking:CONFIRM");
            assertThat(log.getPreviousState()).isEqualTo("PENDING_CASH_APPROVAL");
            assertThat(log.getNewState()).isEqualTo("CONFIRMED:APPROVED_CASH");
            assertThat(log.getActorUser()).isNull();
        });
    }

    @Test
    void assignedProfessionalReschedulesConfirmedBookingAndReleasesOriginalSlot() {
        var original = LocalDateTime.of(2035, 7, 27, 10, 0);
        var fixture = fixture(original);
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));
        var bookingId = created.bookingId();
        var actor = transactions.execute(status ->
                entities.find(Professional.class, fixture.professionalId()).getUser().getId());
        var destination = original.plusHours(2);
        var command = new BookingReschedule.Request(original, destination);

        assertThatThrownBy(() -> reschedules.reschedule(actor, Role.COLLABORATOR, bookingId, command))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ConflictException.class);
        staffBookings.approveCash(actor, Role.COLLABORATOR, bookingId);
        assertThatThrownBy(() -> reschedules.options(UUID.randomUUID(), Role.COLLABORATOR,
                bookingId, original.toLocalDate()))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ResourceNotFoundException.class);
        assertThat(reschedules.options(actor, Role.COLLABORATOR, bookingId, original.toLocalDate()).starts())
                .contains(original.plusMinutes(15), destination).doesNotContain(original);

        assertThatThrownBy(() -> reschedules.reschedule(actor, Role.COLLABORATOR, bookingId,
                new BookingReschedule.Request(original, original.withHour(18))))
                .isInstanceOfSatisfying(ConflictException.class,
                        failure -> assertThat(failure.getCode()).isEqualTo("SLOT_RESTRICTED"));
        assertThat(bookings.findById(bookingId).orElseThrow().getStartsAt()).isEqualTo(original);

        var result = reschedules.reschedule(actor, Role.COLLABORATOR, bookingId, command);
        assertThat(result.noticeQueued()).isFalse();
        assertThat(result.booking().bookingId()).isEqualTo(bookingId);
        assertThat(result.booking().startsAt()).isEqualTo(destination);
        assertThat(result.booking().status()).isEqualTo(BookingStatus.CONFIRMED);
        var moved = bookings.findById(bookingId).orElseThrow();
        assertThat(moved.getEndsAt()).isEqualTo(destination.plusHours(1));
        assertThat(moved.getPaymentMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(auditLogs.findByEntityId(bookingId)).filteredOn(log -> log.getEntity().equals("Booking:RESCHEDULE"))
                .singleElement().satisfies(log -> {
                    assertThat(log.getPreviousState()).startsWith(original.toString());
                    assertThat(log.getNewState()).startsWith(destination.toString());
                });

        assertThatThrownBy(() -> reschedules.reschedule(actor, Role.COLLABORATOR, bookingId, command))
                .isInstanceOf(com.gestionesteticaintegral.shared.exception.ConflictException.class);
        assertThat(bookings.findById(bookingId).orElseThrow().getStartsAt()).isEqualTo(destination);
        assertThat(agenda.isAvailable(fixture.offeringId(), original, original.plusHours(1))).isTrue();
    }

    @Test
    void simultaneousReschedulesPreserveTheLosersOriginalSlot() throws Exception {
        var firstStart = LocalDateTime.of(2035, 7, 29, 10, 0);
        var fixture = fixture(firstStart);
        allowCashWithoutDeposit(fixture);
        var actor = transactions.execute(status ->
                entities.find(Professional.class, fixture.professionalId()).getUser().getId());
        var secondStart = firstStart.plusHours(2);
        var first = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));
        var second = requests.request(new BookingRequestCommand(newClient(), fixture.offeringId(),
                secondStart, PaymentMethod.CASH, UUID.randomUUID()));
        staffBookings.approveCash(actor, Role.COLLABORATOR, first.bookingId());
        staffBookings.approveCash(actor, Role.COLLABORATOR, second.bookingId());
        var destination = firstStart.plusHours(4);
        var ready = new CountDownLatch(2);
        var gate = new CountDownLatch(1);

        try (var pool = Executors.newFixedThreadPool(2)) {
            var attempts = new ArrayList<Future<Boolean>>();
            for (var booking : List.of(first, second)) {
                var original = booking == first ? firstStart : secondStart;
                attempts.add(pool.submit(() -> {
                    ready.countDown();
                    assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                    try {
                        reschedules.reschedule(actor, Role.COLLABORATOR, booking.bookingId(),
                                new BookingReschedule.Request(original, destination));
                        return true;
                    } catch (ConflictException failure) {
                        assertThat(failure.getCode()).isEqualTo("SLOT_UNAVAILABLE");
                        return false;
                    }
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            gate.countDown();
            boolean firstWon = attempts.get(0).get(15, TimeUnit.SECONDS);
            boolean secondWon = attempts.get(1).get(15, TimeUnit.SECONDS);
            assertThat(firstWon).isNotEqualTo(secondWon);
            assertThat(bookings.findById(first.bookingId()).orElseThrow().getStartsAt())
                    .isEqualTo(firstWon ? destination : firstStart);
            assertThat(bookings.findById(second.bookingId()).orElseThrow().getStartsAt())
                    .isEqualTo(secondWon ? destination : secondStart);
        }
    }

    @Test
    void cashRejectionReleasesSlotAndPreventsAnotherDecision() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 7, 28, 10, 0));
        allowCashWithoutDeposit(fixture);
        var booking = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));
        var actor = transactions.execute(status ->
                entities.find(Professional.class, fixture.professionalId()).getUser().getId());
        assertThatThrownBy(() -> staffBookings.rejectCash(UUID.randomUUID(), Role.COLLABORATOR,
                booking.bookingId(), null)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(agenda.isAvailable(fixture.offeringId(), fixture.startsAt(), fixture.startsAt().plusHours(1)))
                .isFalse();

        var token = transactions.execute(status -> {
            var clientUser = entities.find(Client.class, fixture.clientId()).getUser();
            clientUser.updateContact(clientUser.getEmailAccess(), "59890000036");
            return jwt.generateToken(entities.find(User.class, actor));
        });
        mvc.perform(post("/api/v1/staff/bookings/{id}/reject-cash", booking.bookingId())
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"  Solicitud rechazada  \"}"))
                .andExpect(status().isNoContent());
        assertThat(notifications.findAll().stream()
                .filter(notice -> "CASH_BOOKING_REJECTED".equals(notice.getEventType())
                        && notice.getBooking().getId().equals(booking.bookingId())))
                .hasSize(1);
        var rejected = bookings.findById(booking.bookingId()).orElseThrow();
        assertThat(rejected.getStatus()).isEqualTo(BookingStatus.CASH_REJECTED);
        assertThat(rejected.getHeldUntil()).isNull();
        assertThat(agenda.isAvailable(fixture.offeringId(), fixture.startsAt(), fixture.startsAt().plusHours(1)))
                .isTrue();
        assertThat(auditLogs.findByEntityId(booking.bookingId())).singleElement().satisfies(log -> {
            assertThat(log.getEntity()).isEqualTo("Booking:REJECT_CASH");
            assertThat(log.getNewState()).isEqualTo("CASH_REJECTED: Solicitud rechazada");
            assertThat(log.getActorUser().getId()).isEqualTo(actor);
        });
        assertThatThrownBy(() -> staffBookings.approveCash(actor, Role.COLLABORATOR, booking.bookingId()))
                .isInstanceOfSatisfying(ConflictException.class, error ->
                        assertThat(error.getCode()).isEqualTo("CASH_ALREADY_REJECTED"));
    }

    @Test
    void simultaneousCashApprovalAndRejectionRegisterOneDecision() throws Exception {
        var fixture = fixture(LocalDateTime.of(2035, 7, 29, 10, 0));
        allowCashWithoutDeposit(fixture);
        var bookingId = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID())).bookingId();
        var actor = transactions.execute(status ->
                entities.find(Professional.class, fixture.professionalId()).getUser().getId());
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var actions = List.<Runnable>of(
                () -> staffBookings.approveCash(actor, Role.COLLABORATOR, bookingId),
                () -> staffBookings.rejectCash(actor, Role.COLLABORATOR, bookingId, null));

        try (var pool = Executors.newFixedThreadPool(2)) {
            var outcomes = new ArrayList<Future<Boolean>>();
            for (var action : actions) {
                outcomes.add(pool.submit(() -> {
                    ready.countDown();
                    assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                    try {
                        action.run();
                        return true;
                    } catch (ConflictException alreadyDecided) {
                        return false;
                    }
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(outcomes.get(0).get(15, TimeUnit.SECONDS))
                    .isNotEqualTo(outcomes.get(1).get(15, TimeUnit.SECONDS));
        }
        assertThat(auditLogs.findByEntityId(bookingId)).hasSize(1);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(bookingId)).isEmpty();
    }

    @Test
    void expiredCashHoldCannotBeApproved() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 21, 10, 0));
        allowCashWithoutDeposit(fixture);
        var created = requests.request(command(fixture, PaymentMethod.CASH, UUID.randomUUID()));

        expireHold(created.bookingId());

        assertThatThrownBy(() -> staffBookings.approveCash(UUID.randomUUID(), Role.ADMIN, created.bookingId()))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_HOLD_EXPIRED"));

        var booking = bookings.findById(created.bookingId()).orElseThrow();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
    }

    @Test
    void expiredTransferHoldRejectsNewProof() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 22, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        var owner = transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
        var png = new MockMultipartFile("file", "receipt.png", "image/png",
                TransferProofSamples.png());

        expireHold(created.bookingId());

        assertThatThrownBy(() -> transferProofs.upload(owner, created.bookingId(), png))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("TRANSFER_HOLD_EXPIRED"));

        var booking = bookings.findById(created.bookingId()).orElseThrow();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test
    void expiredTransferHoldCannotBeApproved(@TempDir java.nio.file.Path directory) {
        var fixture = fixture(LocalDateTime.of(2035, 7, 23, 10, 0));
        var created = requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID()));
        var owner = transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var png = new MockMultipartFile("file", "receipt.png", "image/png",
                TransferProofSamples.png());
        var receipt = transferProofs.upload(owner, created.bookingId(), png);

        expireHold(created.bookingId());

        assertThatThrownBy(() -> transferReviews.approve(UUID.randomUUID(), receipt.proofId()))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_HOLD_EXPIRED"));

        var booking = bookings.findById(created.bookingId()).orElseThrow();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        assertThat(transferReviews.pending()).extracting(TransferReviewPending::proofId)
                .contains(receipt.proofId());
    }

    @Test void fullPaymentAndPolicySnapshotSurviveLaterChangesAndRetries(@TempDir java.nio.file.Path directory) {
        var fixture = fixture(LocalDateTime.of(2035, 7, 2, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        var command = new BookingRequestCommand(fixture.clientId(), fixture.offeringId(), fixture.startsAt(),
                PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), PaymentChoice.FULL, policy.version());
        var created = requests.request(command);
        assertThat(created.requestedPaymentAmount()).isEqualByComparingTo("1000");
        paymentConditions.update(fixture.treatmentId(), new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(
                PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO, false, true, false, policy.version()));
        assertThat(requests.request(command).bookingId()).isEqualTo(created.bookingId());
        transactions.executeWithoutResult(status -> {
            var booking = entities.find(Booking.class, created.bookingId());
            assertThat(booking.getPaymentConditionsSnapshot()).contains("mode=DEPOSIT", "minimum=200");
            assertThat(booking.getAgreedDeposit()).isEqualByComparingTo("200");
        });
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        UUID owner = transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
        var receipt = transferProofs.upload(owner, created.bookingId(), new MockMultipartFile(
                "file", "receipt.pdf", "application/pdf", TransferProofSamples.pdf()));
        transactions.executeWithoutResult(status -> {
            var proof = entities.find(PaymentProof.class, receipt.proofId());
            assertThat(proof.getPayment().getAmount()).isEqualByComparingTo("1000");
        });
    }

    @Test void zeroDepositRequiresAdminApprovalAndStillOccupiesTheSlot() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 3, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        var updated = paymentConditions.update(fixture.treatmentId(), new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(
                PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO, false, false, false, policy.version()));
        var created = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(), fixture.startsAt(),
                PaymentMethod.NO_UPFRONT, UUID.randomUUID(), PaymentChoice.DEPOSIT, updated.version()));
        assertThat(created.status()).isEqualTo(BookingStatus.PENDING_ADMIN_APPROVAL);
        assertThat(created.requestedPaymentAmount()).isEqualByComparingTo("0");
        assertThat(agenda.isAvailable(fixture.offeringId(), fixture.startsAt(), fixture.startsAt().plusHours(1))).isFalse();
        staffBookings.approveWithoutUpfrontPayment(UUID.randomUUID(), created.bookingId());
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test void cashIsRejectedWhenTheServiceRequiresADeposit() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 6, 10, 0));
        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class);
        var policy = paymentConditions.get(fixture.treatmentId());
        assertThat(policy.cashEnabled()).isFalse();
        // Los indicadores anteriores de medios de pago por servicio ya no determinan su disponibilidad.
        paymentConditions.update(fixture.treatmentId(),
                new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(PaymentMode.DEPOSIT,
                        DepositType.FIXED_AMOUNT, new BigDecimal("200"), true, true, false, policy.version()));
        assertThat(paymentConditions.get(fixture.treatmentId()).cashEnabled()).isFalse();
    }

    @Test void freeServiceWaitsForAdminAndAnExpiredRequestReleasesItsSlot() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 5, 10, 0));
        transactions.executeWithoutResult(status -> {
            var treatment = entities.find(TreatmentService.class, fixture.treatmentId());
            treatment.configurePaymentConditions(new PaymentConditions(
                    PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO,
                    true, false, false, treatment.getCurrentPrice()));
            treatment.updateDetails("Servicio gratuito", 60, BigDecimal.ZERO, BigDecimal.ZERO);
        });
        var created = requests.request(command(fixture, PaymentMethod.NO_UPFRONT, UUID.randomUUID()));
        assertThat(created.status()).isEqualTo(BookingStatus.PENDING_ADMIN_APPROVAL);
        assertThat(created.requestedPaymentAmount()).isEqualByComparingTo("0");
        transactions.executeWithoutResult(status -> entities.createQuery("update Booking b set b.heldUntil = :past where b.id = :id")
                .setParameter("past", LocalDateTime.now(agendaClock).minusHours(1)).setParameter("id", created.bookingId()).executeUpdate());
        assertThatThrownBy(() -> staffBookings.approveWithoutUpfrontPayment(UUID.randomUUID(), created.bookingId()))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_HOLD_EXPIRED"));
        holdExpiration.expireDueHolds();
        assertThat(bookings.findById(created.bookingId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(agenda.isAvailable(fixture.offeringId(), fixture.startsAt(), fixture.startsAt().plusHours(1))).isTrue();
    }

    @Test void disabledMethodAndStalePreviewCannotStartANewBooking() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 4, 10, 0));
        var policy = paymentConditions.get(fixture.treatmentId());
        paymentConditions.update(fixture.treatmentId(), new com.gestionesteticaintegral.payments.dto.PaymentConditionsRequest(
                PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO, false, true, false, policy.version()));
        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.CASH, UUID.randomUUID(), PaymentChoice.FULL, policy.version())))
                .isInstanceOf(ConflictException.class);
        transactions.executeWithoutResult(status -> paymentSettingsRepository.lockCurrent().orElseThrow()
                .update(false, true, false, 12, 24));
        assertThatThrownBy(() -> requests.request(command(fixture, PaymentMethod.BANK_TRANSFER, UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no está habilitado");
    }

    @Test void mercadoPagoRequiresConfiguredIntegrationAndPositivePrice() {
        var fixture = fixture(LocalDateTime.of(2035, 7, 5, 10, 0));
        when(mercadoPagoClient.isConfigured()).thenReturn(false);
        assertThatThrownBy(() -> requests.request(command(fixture, PaymentMethod.MERCADO_PAGO, UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no está configurado");

        var free = fixture(LocalDateTime.of(2035, 7, 6, 10, 0), BigDecimal.ZERO, BigDecimal.ZERO);
        when(mercadoPagoClient.isConfigured()).thenReturn(true);
        assertThatThrownBy(() -> requests.request(command(free, PaymentMethod.MERCADO_PAGO, UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("precio positivo");
    }

    private void allowCashWithoutDeposit(Fixture fixture) {
        transactions.executeWithoutResult(status -> {
            var treatment = entities.find(TreatmentService.class, fixture.treatmentId());
            var current = treatment.getPaymentConditions();
            treatment.configurePaymentConditions(new PaymentConditions(
                    PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, BigDecimal.ZERO,
                    current.isTransferEnabled(), true, current.isMercadoPagoEnabled(),
                    treatment.getCurrentPrice()));
        });
    }

    private BookingRequestCommand command(Fixture fixture, PaymentMethod method, UUID key) {
        return new BookingRequestCommand(fixture.clientId(),
                fixture.offeringId(), fixture.startsAt(), method, key, method == PaymentMethod.MERCADO_PAGO ? PaymentChoice.FULL : null, null);
    }

    private Fixture fixture(LocalDateTime start) {
        return fixture(start, new BigDecimal("1000.00"), new BigDecimal("200.00"));
    }

    private Fixture fixture(LocalDateTime start, BigDecimal price, BigDecimal deposit) {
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
                    price, deposit);
            if (price.signum() > 0) treatment.configurePaymentConditions(new PaymentConditions(
                    PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, deposit,
                    true, false, true, price));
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
