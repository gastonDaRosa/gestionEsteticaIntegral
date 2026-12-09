package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.DepositType;
import com.gestionesteticaintegral.domain.PaymentChoice;
import com.gestionesteticaintegral.domain.PaymentConditions;
import com.gestionesteticaintegral.bookings.dto.StaffBookingCancellation;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentPurpose;
import com.gestionesteticaintegral.payments.service.BookingRefundService;
import com.gestionesteticaintegral.repository.PaymentResolutionRepository;
import com.gestionesteticaintegral.domain.PaymentMode;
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
import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;
import com.gestionesteticaintegral.payments.service.MercadoPagoCheckoutService;
import com.gestionesteticaintegral.payments.service.MercadoPagoOrdersClient;
import com.gestionesteticaintegral.payments.service.MercadoPagoWebhookService;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import jakarta.persistence.EntityManager;

/** CU14 (#30): la clienta cancela una reserva propia desde la web. */
@SpringBootTest(properties = {
        "app.integrations.mercado-pago.webhook-secret=integration-test-secret",
        "app.integrations.mercado-pago.application-id=application-test-456",
        "app.integrations.mercado-pago.seller-user-id=seller-test-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class BookingCancellationIntegrationTest {
    @Autowired BookingCancellationService cancellations;
    @Autowired StaffBookingCancellationService staffCancellations;
    @Autowired BookingRefundService refunds;
    @Autowired PaymentResolutionRepository resolutions;
    @Autowired BookingRequestService requests;
    @Autowired AgendaService agenda;
    @Autowired BankTransferSettingsService transferSettings;
    @Autowired AuditLogRepository auditLogs;
    @Autowired NotificationRepository notifications;
    @Autowired PaymentRepository payments;
    @Autowired EntityManager entities;
    @Autowired TransactionTemplate transactions;
    @Autowired Clock agendaClock;
    @Autowired com.gestionesteticaintegral.repository.PaymentSettingsRepository paymentSettingsRepository;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired MercadoPagoCheckoutService mercadoPagoCheckouts;
    @Autowired MercadoPagoWebhookService mercadoPagoWebhooks;
    @MockitoBean MercadoPagoOrdersClient mercadoPagoClient;
    @Autowired com.gestionesteticaintegral.payments.service.MercadoPagoOrderCancellationService orderCancellations;
    @Autowired com.gestionesteticaintegral.repository.MercadoPagoOrderRepository mercadoPagoOrders;
    @Autowired BookingHoldExpirationService holdExpirations;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    private record Fixture(UUID clientId, UUID userId, UUID offeringId, LocalDateTime startsAt) { }

    @BeforeEach void enableBankTransfer() {
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco de prueba", "Estética", "Cuenta corriente", "12345", "UYU", ""));
        transactions.executeWithoutResult(status -> paymentSettingsRepository.lockCurrent().orElseThrow()
                .update(true, true, true, 12, 24));
        when(mercadoPagoClient.isConfigured()).thenReturn(true);
    }

    @Test void confirmedBookingIsCancelledAuditedNotifiedAndFreesTheSlot() {
        var fixture = fixture(LocalDateTime.of(2036, 3, 10, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);

        var result = cancellations.cancelOwn(fixture.userId(), bookingId);

        assertThat(result.booking().status()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(result.noticeQueued()).isTrue();
        var booking = load(bookingId);
        assertThat(booking.getCancelledAt()).isNotNull();
        assertThat(booking.getHeldUntil()).isNull();
        assertThat(auditLogs.findByEntityId(bookingId)).extracting(AuditLog::getEntity, AuditLog::getNewState)
                .contains(org.assertj.core.groups.Tuple.tuple("Booking:CANCEL", "CANCELLED_BY_CLIENT:WEB"));
        assertThat(notifications.findAll()).anySatisfy(notice -> {
            assertThat(notice.getEventType()).isEqualTo("BOOKING_CANCELLED");
            assertThat(notice.getBooking().getId()).isEqualTo(bookingId);
        });
        // Criterio 3: el horario queda libre y otra clienta lo puede pedir.
        var other = createClient();
        var again = requests.request(new BookingRequestCommand(other, fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        assertThat(again.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test void pendingRequestWithoutPaymentIsCancelledWithoutCreatingPayments() {
        var fixture = fixture(LocalDateTime.of(2036, 3, 11, 10, 0));
        var bookingId = book(fixture);

        var result = cancellations.cancelOwn(fixture.userId(), bookingId);

        assertThat(result.booking().status()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(result.booking().paymentStatus()).isNull();
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(bookingId)).isEmpty();
    }

    @Test void allowsExactlyTwentyFourHoursAndRejectsLessWithoutChangingTheBooking() {
        var exact = fixture(LocalDateTime.of(2036, 3, 12, 10, 0));
        var exactId = book(exact);
        confirm(exactId);
        // Un minuto de margen: entre que se fija el horario y se cancela corre el reloj real.
        moveStart(exactId, LocalDateTime.now(agendaClock).plusHours(24).plusMinutes(1));
        assertThat(cancellations.cancelOwn(exact.userId(), exactId).booking().status())
                .isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);

        var late = fixture(LocalDateTime.of(2036, 3, 13, 10, 0));
        var lateId = book(late);
        confirm(lateId);
        moveStart(lateId, LocalDateTime.now(agendaClock).plusHours(23));
        assertThatThrownBy(() -> cancellations.cancelOwn(late.userId(), lateId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("comunicate con la estética");
        assertThat(load(lateId).getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test void anotherClientsBookingLooksLikeItDoesNotExist() {
        var fixture = fixture(LocalDateTime.of(2036, 3, 14, 10, 0));
        var bookingId = book(fixture);
        var stranger = userOf(createClient());

        assertThatThrownBy(() -> cancellations.cancelOwn(stranger, bookingId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> cancellations.cancelOwn(stranger, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(load(bookingId).getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test void finishedBookingCannotBeCancelled() {
        var fixture = fixture(LocalDateTime.of(2036, 3, 15, 10, 0));
        var bookingId = book(fixture);
        transactions.executeWithoutResult(status -> entities.find(Booking.class, bookingId)
                .expire(LocalDateTime.now(agendaClock).plusYears(20)));

        assertThatThrownBy(() -> cancellations.cancelOwn(fixture.userId(), bookingId))
                .isInstanceOf(ConflictException.class);
        assertThat(load(bookingId).getStatus()).isEqualTo(BookingStatus.EXPIRED);
    }

    @Test void secondSubmitReturnsTheSameResultWithoutAuditingOrNotifyingAgain() {
        var fixture = fixture(LocalDateTime.of(2036, 3, 16, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);

        var first = cancellations.cancelOwn(fixture.userId(), bookingId);
        var second = cancellations.cancelOwn(fixture.userId(), bookingId);

        assertThat(second.booking().status()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(first.noticeQueued()).isTrue();
        assertThat(second.noticeQueued()).isFalse();
        assertThat(auditLogs.findByEntityId(bookingId))
                .filteredOn(log -> log.getEntity().equals("Booking:CANCEL")).hasSize(1);
        assertThat(notifications.findAll())
                .filteredOn(notice -> notice.getBooking() != null && notice.getBooking().getId().equals(bookingId)
                        && notice.getEventType().equals("BOOKING_CANCELLED")).hasSize(1);
    }

    /** Criterio 4: Mercado Pago acredita después de que la clienta canceló. */
    @Test void paymentApprovedAfterCancellationIsBlockedAndBookingStaysCancelled() {
        var fixture = fixture(LocalDateTime.of(2036, 3, 18, 10, 0));
        var bookingId = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.MERCADO_PAGO, UUID.randomUUID(), PaymentChoice.FULL, null))
                .bookingId();
        var orderId = "ORDTST-" + bookingId;
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                orderId, "https://www.mercadopago.com.uy/checkout/test"));
        mercadoPagoCheckouts.start(fixture.userId(), bookingId);

        cancellations.cancelOwn(fixture.userId(), bookingId);
        when(mercadoPagoClient.get(orderId)).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                orderId, bookingId.toString(), "UYU", new BigDecimal("1000.00"), new BigDecimal("1000.00"),
                "processed", "accredited", "seller-test-123", "application-test-456"));

        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        var details = cancellations.cancelOwn(fixture.userId(), bookingId).booking();
        assertThat(details.status()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
    }

    /** Issue #37: consulta del proveedor iniciada antes de cancelar; acreditación aplicada después. */
    @Test void cancellationWhileProviderVerificationIsInFlightPreservesTheAccreditedPayment() throws Exception {
        var fixture = fixture(LocalDateTime.of(2036, 4, 20, 10, 0));
        var bookingId = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.MERCADO_PAGO, UUID.randomUUID(), PaymentChoice.FULL, null))
                .bookingId();
        var orderId = "ORDTST-" + bookingId;
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                orderId, "https://www.mercadopago.com.uy/checkout/test"));
        mercadoPagoCheckouts.start(fixture.userId(), bookingId);
        var verifying = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        when(mercadoPagoClient.get(orderId)).thenAnswer(invocation -> {
            verifying.countDown();
            if (!release.await(30, java.util.concurrent.TimeUnit.SECONDS))
                throw new IllegalStateException("QA37 provider verification was not released");
            return new MercadoPagoOrdersClient.OrderSnapshot(orderId, bookingId.toString(), "UYU",
                    new BigDecimal("1000.00"), new BigDecimal("1000.00"),
                    "processed", "accredited", "seller-test-123", "application-test-456");
        });
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            var payment = executor.submit(() -> mercadoPagoWebhooks.process(orderId));
            assertThat(verifying.await(30, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            cancellations.cancelOwn(fixture.userId(), bookingId);
            release.countDown();
            assertThat(payment.get(30, java.util.concurrent.TimeUnit.SECONDS))
                    .isEqualTo(MercadoPagoWebhookService.Outcome.APPLIED);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
        var details = cancellations.cancelOwn(fixture.userId(), bookingId).booking();
        assertThat(details.status()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(bookingId)).hasSize(1);
        assertThat(auditLogs.findByEntityId(bookingId)).noneMatch(log -> "Booking:CONFIRM".equals(log.getEntity()));
        assertThat(mercadoPagoWebhooks.process(orderId)).isEqualTo(MercadoPagoWebhookService.Outcome.IGNORED);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(bookingId)).hasSize(1);
        assertThat(cancellations.cancelOwn(fixture.userId(), bookingId).booking().status())
                .isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
    }
    @Test void httpEndpointCancelsAndMapsErrors() throws Exception {
        var fixture = fixture(LocalDateTime.of(2036, 3, 17, 10, 0));
        var bookingId = book(fixture);
        var token = transactions.execute(status -> jwt.generateToken(entities.find(User.class, fixture.userId())));
        var strangerToken = transactions.execute(status -> jwt.generateToken(
                entities.find(Client.class, createClient()).getUser()));

        mvc.perform(post("/api/v1/bookings/" + bookingId + "/cancellation")
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/bookings/" + bookingId + "/cancellation")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED_BY_CLIENT"));
        mvc.perform(post("/api/v1/bookings/" + bookingId + "/cancellation"))
                .andExpect(status().isUnauthorized());
    }

    @Test void staffCancellationRevalidatesPaymentAndRecordsOnlyCompletedManualRefund() {
        var fixture = fixture(LocalDateTime.of(2036, 3, 18, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var administrator = transactions.execute(status -> {
            var user = User.createAdministrativeUser("admin-" + UUID.randomUUID() + "@example.test", null, Role.ADMIN);
            entities.persist(user);
            return user.getId();
        });
        var assigned = transactions.execute(status -> entities.find(ProfessionalService.class, fixture.offeringId())
                .getProfessional().getUser().getId());
        assertThatThrownBy(() -> staffCancellations.preview(UUID.randomUUID(), Role.COLLABORATOR, bookingId))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        var first = staffCancellations.preview(assigned, Role.COLLABORATOR, bookingId);
        assertThat(first.cancellable()).isTrue();

        var paymentId = transactions.execute(status -> {
            var booking = entities.find(Booking.class, bookingId);
            var payment = Payment.forBooking(booking, PaymentPurpose.DEPOSIT,
                    booking.getAgreedDeposit(), LocalDateTime.now(agendaClock));
            payment.approve(LocalDateTime.now(agendaClock), "pago-verificado");
            entities.persist(payment);
            return payment.getId();
        });

        var stale = staffCancellations.cancel(assigned, Role.COLLABORATOR, bookingId,
                new StaffBookingCancellation.Request(first.reviewToken(), "Cambio de agenda", null));
        assertThat(stale.cancelled()).isFalse();
        assertThat(stale.current().refundAmount()).isEqualByComparingTo("200.00");
        assertThat(load(bookingId).getStatus()).isEqualTo(BookingStatus.CONFIRMED);

        var cancelled = staffCancellations.cancel(assigned, Role.COLLABORATOR, bookingId,
                new StaffBookingCancellation.Request(stale.current().reviewToken(), "Cambio de agenda", null));
        assertThat(cancelled.cancelled()).isTrue();
        assertThat(cancelled.noticeQueued()).isTrue();
        assertThat(load(bookingId).getStatus()).isEqualTo(BookingStatus.CANCELLED_BY_BUSINESS);
        assertThat(payments.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(refunds.pending()).filteredOn(item -> item.paymentId().equals(paymentId)).singleElement()
                .satisfies(item -> {
                    assertThat(item.professionalName()).isEqualTo("Profesional de prueba");
                    assertThat(item.startsAt()).isEqualTo(fixture.startsAt());
                    assertThat(item.cancelledAt()).isNotNull();
                    assertThat(item.cancelledBy()).startsWith("professional-");
                    assertThat(item.cancellationReason()).isEqualTo("Cambio de agenda");
                });

        var again = requests.request(new BookingRequestCommand(createClient(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        assertThat(again.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);

        refunds.recordRefund(administrator, bookingId, paymentId, "Comprobante R-34");
        refunds.recordRefund(administrator, bookingId, paymentId, "Comprobante R-34");
        assertThat(payments.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(refunds.pending()).noneMatch(item -> item.paymentId().equals(paymentId));
        assertThat(resolutions.findAll()).filteredOn(item -> item.getPayment().getId().equals(paymentId)).hasSize(1);
    }

    // ---------------------------------------------------------------- cancelación de órdenes impagas

    private record Online(Fixture fixture, UUID bookingId, String orderId) { }

    /** Reserva por Mercado Pago con su orden remota creada (simulada). */
    private Online onlineBooking(LocalDateTime start) {
        var fixture = fixture(start);
        var bookingId = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.MERCADO_PAGO, UUID.randomUUID(), PaymentChoice.FULL, null)).bookingId();
        var orderId = "ORDTST-" + bookingId;
        when(mercadoPagoClient.create(any())).thenReturn(new MercadoPagoOrdersClient.CreatedOrder(
                orderId, "https://www.mercadopago.com.uy/checkout/test"));
        mercadoPagoCheckouts.start(fixture.userId(), bookingId);
        return new Online(fixture, bookingId, orderId);
    }

    private com.gestionesteticaintegral.domain.MercadoPagoOrder order(String orderId) {
        return transactions.execute(status -> {
            entities.clear();
            return mercadoPagoOrders.findByExternalOrderId(orderId).orElseThrow();
        });
    }

    private void remoteStatus(Online online, String status, String detail) {
        when(mercadoPagoClient.get(online.orderId())).thenReturn(new MercadoPagoOrdersClient.OrderSnapshot(
                online.orderId(), online.bookingId().toString(), "UYU", new BigDecimal("1000.00"),
                "processed".equals(status) ? new BigDecimal("1000.00") : BigDecimal.ZERO,
                status, detail, "seller-test-123", "application-test-456"));
    }

    @Test void clientCancellationCancelsTheUnpaidOrderOnceAfterTheCommit() {
        var online = onlineBooking(LocalDateTime.of(2036, 4, 20, 10, 0));
        cancellations.cancelOwn(online.fixture().userId(), online.bookingId());
        var requested = order(online.orderId());
        assertThat(requested.getCancelRequestedAt()).isNotNull();
        assertThat(requested.getCancelFinishedAt()).isNull();
        // El pedido queda guardado con la cancelación; Mercado Pago recién se llama después del commit.
        verify(mercadoPagoClient, times(0)).cancel(any(), any());

        when(mercadoPagoClient.cancel(eq(online.orderId()), any())).thenReturn(MercadoPagoOrdersClient.CancelResult.CANCELLED);
        remoteStatus(online, "canceled", "canceled");
        orderCancellations.process(requested.getId());
        orderCancellations.process(requested.getId());

        verify(mercadoPagoClient, times(1)).cancel(online.orderId(), requested.getCancelIdempotencyKey());
        var finished = order(online.orderId());
        assertThat(finished.getCancelResult()).isEqualTo("CANCELLED");
        assertThat(finished.getAttemptStatus()).isEqualTo(com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus.CANCELLED);
        assertThat(load(online.bookingId()).getStatus()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(online.bookingId())).singleElement()
                .satisfies(payment -> assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REJECTED));
    }

    @Test void expirationRequestsItAndAFailureRetriesWithTheSameKey() {
        var online = onlineBooking(LocalDateTime.of(2036, 4, 21, 10, 0));
        transactions.executeWithoutResult(status -> org.springframework.test.util.ReflectionTestUtils.setField(
                entities.find(Booking.class, online.bookingId()), "heldUntil", LocalDateTime.now(agendaClock).minusMinutes(1)));
        holdExpirations.expireDueHolds();
        assertThat(load(online.bookingId()).getStatus()).isEqualTo(BookingStatus.EXPIRED);
        var requested = order(online.orderId());
        assertThat(requested.getCancelRequestedAt()).isNotNull();

        when(mercadoPagoClient.cancel(eq(online.orderId()), any()))
                .thenThrow(new com.gestionesteticaintegral.payments.service.MercadoPagoCommunicationException("Falla temporal"))
                .thenReturn(MercadoPagoOrdersClient.CancelResult.NOT_CANCELLED);
        orderCancellations.process(requested.getId());
        var failed = order(online.orderId());
        assertThat(failed.getCancelFinishedAt()).isNull();
        assertThat(failed.getCancelAttempts()).isEqualTo(1);
        assertThat(failed.getCancelLastError()).isNotBlank();
        assertThat(failed.getCancelNextAttemptAt()).isAfter(LocalDateTime.now(agendaClock));
        // No vuelve a llamar antes de tiempo.
        orderCancellations.process(requested.getId());
        verify(mercadoPagoClient, times(1)).cancel(any(), any());

        transactions.executeWithoutResult(status -> org.springframework.test.util.ReflectionTestUtils.setField(
                mercadoPagoOrders.findById(requested.getId()).orElseThrow(), "cancelNextAttemptAt",
                LocalDateTime.now(agendaClock).minusSeconds(1)));
        remoteStatus(online, "canceled", "canceled");
        orderCancellations.processDue();

        var keys = org.mockito.ArgumentCaptor.forClass(UUID.class);
        verify(mercadoPagoClient, times(2)).cancel(eq(online.orderId()), keys.capture());
        assertThat(keys.getAllValues()).containsOnly(requested.getCancelIdempotencyKey());
        var finished = order(online.orderId());
        assertThat(finished.getCancelResult()).isEqualTo("NOT_CANCELLED");
        assertThat(finished.getAttemptStatus()).isEqualTo(com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus.CANCELLED);
    }

    @Test void aPaymentAccreditedWhileCancellingKeepsItsEconomicResolution() {
        var online = onlineBooking(LocalDateTime.of(2036, 4, 22, 10, 0));
        cancellations.cancelOwn(online.fixture().userId(), online.bookingId());
        // Mercado Pago ya acreditó el pago: rechaza la cancelación y el GET lo confirma.
        when(mercadoPagoClient.cancel(eq(online.orderId()), any())).thenReturn(MercadoPagoOrdersClient.CancelResult.NOT_CANCELLED);
        remoteStatus(online, "processed", "accredited");
        orderCancellations.processDue();

        assertThat(order(online.orderId()).getCancelResult()).isEqualTo("NOT_CANCELLED");
        var details = cancellations.cancelOwn(online.fixture().userId(), online.bookingId()).booking();
        assertThat(details.status()).isEqualTo(BookingStatus.CANCELLED_BY_CLIENT);
        assertThat(details.paymentStatus()).isEqualTo(PaymentStatus.APPROVED_BUT_BLOCKED);
    }

    @Test void anOrderCreatedWhileTheBookingIsCancelledIsAlsoCancelled() {
        var fixture = fixture(LocalDateTime.of(2036, 4, 23, 10, 0));
        var bookingId = requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.MERCADO_PAGO, UUID.randomUUID(), PaymentChoice.FULL, null)).bookingId();
        var orderId = "ORDTST-RACE-" + bookingId;
        // La clienta cancela mientras se crea la orden remota (antes de vincularla localmente).
        when(mercadoPagoClient.create(any())).thenAnswer(invocation -> {
            cancellations.cancelOwn(fixture.userId(), bookingId);
            return new MercadoPagoOrdersClient.CreatedOrder(orderId, "https://www.mercadopago.com.uy/checkout/test");
        });
        assertThatThrownBy(() -> mercadoPagoCheckouts.start(fixture.userId(), bookingId))
                .hasMessageContaining("venció");
        assertThat(order(orderId).getCancelRequestedAt()).isNotNull();
    }

    @Test void staffCancellationAlsoRequestsTheOrderCancellation() {
        var online = onlineBooking(LocalDateTime.of(2036, 4, 24, 10, 0));
        var administrator = transactions.execute(status -> {
            var user = User.createAdministrativeUser("admin-" + UUID.randomUUID() + "@example.test", null, Role.ADMIN);
            entities.persist(user);
            return user.getId();
        });
        var token = staffCancellations.preview(administrator, Role.ADMIN, online.bookingId()).reviewToken();
        assertThat(staffCancellations.cancel(administrator, Role.ADMIN, online.bookingId(),
                new StaffBookingCancellation.Request(token, "La profesional no puede atender", null)).cancelled()).isTrue();
        assertThat(order(online.orderId()).getCancelRequestedAt()).isNotNull();
    }

    private UUID book(Fixture fixture) {
        return requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null)).bookingId();
    }

    private void confirm(UUID bookingId) {
        transactions.executeWithoutResult(status -> entities.find(Booking.class, bookingId).confirm());
    }

    private void moveStart(UUID bookingId, LocalDateTime start) {
        transactions.executeWithoutResult(status -> {
            var booking = entities.find(Booking.class, bookingId);
            booking.reschedule(start, start.plusMinutes(60));
        });
    }

    private Booking load(UUID bookingId) {
        return transactions.execute(status -> entities.find(Booking.class, bookingId));
    }

    private UUID userOf(UUID clientId) {
        return transactions.execute(status -> entities.find(Client.class, clientId).getUser().getId());
    }

    private UUID createClient() {
        return transactions.execute(status -> {
            var phone = "09" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);
            var user = User.registerCustomer("cancel-" + UUID.randomUUID() + "@example.test", phone);
            entities.persist(user);
            var client = new Client(user, "Cliente", "Cancelación", RegistrationSource.WEB);
            entities.persist(client);
            entities.flush();
            return client.getId();
        });
    }

    /** Agenda, profesional, servicio publicado con seña y una clienta con teléfono (para el aviso). */
    private Fixture fixture(LocalDateTime start) {
        var clientId = createClient();
        return transactions.execute(status -> {
            if (agenda.get().version() < 0) {
                var hours = java.util.stream.IntStream.rangeClosed(1, 7)
                        .mapToObj(day -> new AgendaDefinition.WeeklySlot(day,
                                LocalTime.of(9, 0), LocalTime.of(18, 0))).toList();
                agenda.replace(-1, new AgendaDefinition(hours, List.of(), 1));
            }
            var user = User.createAdministrativeUser("professional-" + UUID.randomUUID() + "@example.test",
                    null, Role.COLLABORATOR);
            entities.persist(user);
            var professional = new Professional(user, "Profesional de prueba");
            entities.persist(professional);
            var price = new BigDecimal("1000.00");
            var deposit = new BigDecimal("200.00");
            var treatment = new TreatmentService("Tratamiento de prueba", 60, price, deposit);
            treatment.configurePaymentConditions(new PaymentConditions(
                    PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, deposit, true, false, true, price));
            treatment.publish();
            entities.persist(treatment);
            var offering = new ProfessionalService(professional, treatment, AvailabilityMode.GENERAL);
            entities.persist(offering);
            entities.persist(new ProfessionalAvailability(professional, start.getDayOfWeek(),
                    LocalTime.of(9, 0), LocalTime.of(18, 0), start.toLocalDate(), start.toLocalDate()));
            entities.flush();
            var userId = entities.find(Client.class, clientId).getUser().getId();
            return new Fixture(clientId, userId, offering.getId(), start);
        });
    }
}
