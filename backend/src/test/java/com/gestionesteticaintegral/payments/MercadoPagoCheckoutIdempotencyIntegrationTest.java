package com.gestionesteticaintegral.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.bookings.service.BookingRequestService;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.DepositType;
import com.gestionesteticaintegral.domain.MercadoPagoOrder;
import com.gestionesteticaintegral.domain.OnlinePaymentAttemptStatus;
import com.gestionesteticaintegral.domain.PaymentChoice;
import com.gestionesteticaintegral.domain.PaymentConditions;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentMode;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalAvailability;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.payments.service.HttpMercadoPagoOrdersClient;
import com.gestionesteticaintegral.payments.service.MercadoPagoCheckoutService;
import com.gestionesteticaintegral.payments.service.MercadoPagoCommunicationException;
import com.gestionesteticaintegral.payments.service.MercadoPagoOrderRequests;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.repository.PaymentSettingsRepository;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;

/**
 * Reintentos de la creación de órdenes de Mercado Pago: misma clave y mismo cuerpo, aunque se pierda la respuesta,
 * cambien los datos del cliente o la configuración, o lo retome otra instancia. Usa PostgreSQL de Testcontainers,
 * el cliente HTTP real y un servidor local que simula Mercado Pago; no contacta a Mercado Pago.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class MercadoPagoCheckoutIdempotencyIntegrationTest {
    private static final HttpServer MERCADO_PAGO = startServer();
    private static final List<Received> RECEIVED = new CopyOnWriteArrayList<>();
    private static final Map<String, String> ORDERS_BY_KEY = new ConcurrentHashMap<>();
    private static volatile boolean loseResponses;

    record Received(String idempotencyKey, String body) { }

    @DynamicPropertySource static void mercadoPago(DynamicPropertyRegistry registry) {
        registry.add("app.integrations.mercado-pago.api-base-url", MercadoPagoCheckoutIdempotencyIntegrationTest::baseUrl);
        registry.add("app.integrations.mercado-pago.access-token", () -> "synthetic-token");
        registry.add("app.integrations.mercado-pago.return-base-url", () -> "http://localhost:5173");
    }

    @Autowired MercadoPagoCheckoutService checkouts;
    @Autowired MercadoPagoOrderRequests orderRequests;
    @Autowired BookingRequestService requests;
    @Autowired BookingRepository bookings;
    @Autowired PaymentRepository payments;
    @MockitoSpyBean MercadoPagoOrderRepository orders;
    @Autowired AccessIdentityRepository identities;
    @Autowired PaymentSettingsRepository paymentSettings;
    @Autowired AgendaService agenda;
    @Autowired TransactionTemplate transactions;
    @Autowired EntityManager entities;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock agendaClock;
    @Autowired ObjectMapper json;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    @BeforeEach void prepare() {
        RECEIVED.clear();
        loseResponses = false;
        transactions.executeWithoutResult(status -> paymentSettings.lockCurrent().orElseThrow()
                .update(true, true, true, 12, 24));
    }

    @AfterEach void restoreConfiguration() {
        ReflectionTestUtils.setField(orderRequests, "returnBaseUrl", "http://localhost:5173");
        reset(orders);
    }

    @Test void aLostResponseIsRetriedWithTheSameKeyAndBodyEvenIfTheClientAndConfigurationChanged() {
        var booking = onlineBooking(LocalDateTime.of(2036, 5, 4, 10, 0));
        loseResponses = true;
        assertThatThrownBy(() -> checkouts.start(booking.userId(), booking.bookingId()))
                .isInstanceOf(MercadoPagoCommunicationException.class);
        assertThat(RECEIVED).isNotEmpty();
        var original = RECEIVED.getFirst();
        var attempt = attempt(booking.bookingId());
        assertThat(attempt.getAttemptStatus()).isEqualTo(OnlinePaymentAttemptStatus.OUTCOME_UNKNOWN);
        assertThat(attempt.getIdempotencyKey().toString()).isEqualTo(original.idempotencyKey());
        assertThat(attempt.getRequestBody()).isEqualTo(original.body());
        assertThat(original.body()).contains("\"first_name\":\"Cliente\"", "\"number\":\"1234567\"",
                "\"success_url\":\"http://localhost:5173/reservas/");

        // Cambian la ficha y el correo del cliente y la URL de retorno configurada.
        transactions.executeWithoutResult(status -> {
            var client = entities.find(Client.class, booking.clientId());
            client.updateName("Otra", "Persona");
            client.changeIdentityDocument("7654321");
            client.getUser().updateContact("otro-" + UUID.randomUUID() + "@example.test", client.getUser().getPhone());
        });
        ReflectionTestUtils.setField(orderRequests, "returnBaseUrl", "https://otro-frontend.example");

        // Lo retoma otra instancia del servicio y del cliente HTTP, sin nada en memoria del primer intento.
        var otherInstance = new MercadoPagoCheckoutService(bookings, payments, orders,
                new HttpMercadoPagoOrdersClient(baseUrl(), "synthetic-token"), transactions, agendaClock, identities,
                new MercadoPagoOrderRequests(json, "https://otra-config.example"));
        ReflectionTestUtils.setField(otherInstance, "currency", "UYU");
        entities.clear();
        loseResponses = false;
        RECEIVED.clear();
        var checkout = otherInstance.start(booking.userId(), booking.bookingId());

        assertThat(checkout.checkoutUrl()).startsWith("https://www.mercadopago.com.uy/");
        assertThat(RECEIVED).isNotEmpty().allSatisfy(request -> {
            assertThat(request.idempotencyKey()).isEqualTo(original.idempotencyKey());
            assertThat(request.body()).isEqualTo(original.body());
        });
        assertThat(RECEIVED.getFirst().body()).doesNotContain("Otra", "7654321", "otro-", "otra-config", "otro-frontend");
        assertThat(attempts(booking.bookingId())).hasSize(1);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(booking.bookingId())).hasSize(1);
    }

    @Test void aNewAttemptAllowedAfterARejectionTakesTheUpdatedData() {
        var booking = onlineBooking(LocalDateTime.of(2036, 5, 5, 10, 0));
        checkouts.start(booking.userId(), booking.bookingId());
        var first = attempt(booking.bookingId());
        // Resultado definitivo verificado (como lo registra el webhook): habilita un intento nuevo.
        transactions.executeWithoutResult(status -> {
            var order = orders.lockById(first.getId()).orElseThrow();
            order.getPayment().reject("Mercado Pago informo failed");
            order.recordStatus(OnlinePaymentAttemptStatus.REJECTED, "Resultado definitivo verificado con Mercado Pago.");
            entities.find(Client.class, booking.clientId()).updateName("Nombre", "Actualizado");
        });
        RECEIVED.clear();

        checkouts.start(booking.userId(), booking.bookingId());
        var second = attempt(booking.bookingId());
        assertThat(second.getId()).isNotEqualTo(first.getId());
        assertThat(second.getIdempotencyKey()).isNotEqualTo(first.getIdempotencyKey());
        assertThat(RECEIVED).singleElement().satisfies(request -> {
            assertThat(request.idempotencyKey()).isEqualTo(second.getIdempotencyKey().toString());
            assertThat(request.body()).isEqualTo(second.getRequestBody())
                    .contains("\"first_name\":\"Nombre\"", "\"last_name\":\"Actualizado\"");
        });
        assertThat(first.getRequestBody()).doesNotContain("Actualizado");
    }

    @Test void concurrentStartsShareOneAttemptKeyAndBody() throws Exception {
        var booking = onlineBooking(LocalDateTime.of(2036, 5, 6, 10, 0));
        var results = race(() -> checkouts.start(booking.userId(), booking.bookingId()),
                () -> checkouts.start(booking.userId(), booking.bookingId()));
        assertThat(results).allSatisfy(result -> assertThat(result).isNotInstanceOf(Throwable.class));
        var attempt = attempt(booking.bookingId());
        assertThat(attempts(booking.bookingId())).hasSize(1);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(booking.bookingId())).hasSize(1);
        assertThat(RECEIVED).isNotEmpty().allSatisfy(request -> {
            assertThat(request.idempotencyKey()).isEqualTo(attempt.getIdempotencyKey().toString());
            assertThat(request.body()).isEqualTo(attempt.getRequestBody());
        });
    }

    @Test void ifTheRequestCannotBeStoredNothingIsSent() {
        var booking = onlineBooking(LocalDateTime.of(2036, 5, 7, 10, 0));
        doThrow(new IllegalStateException("Falla simulada al guardar")).when(orders).saveAndFlush(any(MercadoPagoOrder.class));
        assertThatThrownBy(() -> checkouts.start(booking.userId(), booking.bookingId()))
                .hasMessageContaining("Falla simulada al guardar");
        assertThat(RECEIVED).isEmpty();
        assertThat(attempts(booking.bookingId())).isEmpty();
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(booking.bookingId())).isEmpty();
    }

    @Test void earlierAttemptsWithoutAStoredRequestAreHandledExplicitly() {
        // Pudo enviarse (OUTCOME_UNKNOWN) y no hay solicitud guardada: no se inventa ni se cambia la clave.
        var unknown = onlineBooking(LocalDateTime.of(2036, 5, 8, 10, 0));
        loseResponses = true;
        assertThatThrownBy(() -> checkouts.start(unknown.userId(), unknown.bookingId()))
                .isInstanceOf(MercadoPagoCommunicationException.class);
        loseResponses = false;
        var before = asEarlierAttempt(unknown.bookingId(), null);
        RECEIVED.clear();
        assertThatThrownBy(() -> checkouts.start(unknown.userId(), unknown.bookingId()))
                .isInstanceOfSatisfying(ConflictException.class,
                        error -> assertThat(error.getCode()).isEqualTo("PAYMENT_ATTEMPT_UNRECOVERABLE"));
        assertThat(RECEIVED).isEmpty();
        var after = attempt(unknown.bookingId());
        assertThat(after.getIdempotencyKey()).isEqualTo(before.getIdempotencyKey());
        assertThat(after.getAttemptStatus()).isEqualTo(OnlinePaymentAttemptStatus.OUTCOME_UNKNOWN);
        assertThat(after.getRequestBody()).isNull();
        assertThat(attempts(unknown.bookingId())).hasSize(1);

        // Falló antes de la llamada HTTP (TECHNICAL_ERROR): nunca se envió, así que se arma su primera solicitud.
        var technical = onlineBooking(LocalDateTime.of(2036, 5, 8, 12, 0));
        loseResponses = true;
        assertThatThrownBy(() -> checkouts.start(technical.userId(), technical.bookingId()))
                .isInstanceOf(MercadoPagoCommunicationException.class);
        loseResponses = false;
        var earlier = asEarlierAttempt(technical.bookingId(), OnlinePaymentAttemptStatus.TECHNICAL_ERROR);
        RECEIVED.clear();
        checkouts.start(technical.userId(), technical.bookingId());
        var built = attempt(technical.bookingId());
        assertThat(built.getRequestBody()).isNotNull();
        assertThat(RECEIVED).singleElement().satisfies(request -> {
            assertThat(request.idempotencyKey()).isEqualTo(earlier.getIdempotencyKey().toString());
            assertThat(request.body()).isEqualTo(built.getRequestBody());
        });

        // Ya vinculada a una orden remota: sigue su consulta y continuidad sin volver a crearla.
        var linked = onlineBooking(LocalDateTime.of(2036, 5, 8, 14, 0));
        var checkout = checkouts.start(linked.userId(), linked.bookingId());
        jdbc.update("update mercado_pago_orders set request_body = null where booking_id = ?", linked.bookingId());
        RECEIVED.clear();
        assertThat(checkouts.start(linked.userId(), linked.bookingId())).isEqualTo(checkout);
        assertThat(RECEIVED).isEmpty();
    }

    // ---------------------------------------------------------------- utilidades

    record Online(UUID clientId, UUID userId, UUID bookingId) { }

    /** Simula un intento anterior a la V19: sin solicitud guardada y, si se indica, con otro estado. */
    MercadoPagoOrder asEarlierAttempt(UUID bookingId, OnlinePaymentAttemptStatus status) {
        jdbc.update("update mercado_pago_orders set request_body = null"
                + (status == null ? "" : ", attempt_status = '" + status.name() + "'") + " where booking_id = ?", bookingId);
        return attempt(bookingId);
    }

    MercadoPagoOrder attempt(UUID bookingId) {
        return transactions.execute(status -> {
            entities.clear();
            return orders.findFirstByBookingIdOrderByAttemptNumberDesc(bookingId).orElseThrow();
        });
    }

    List<MercadoPagoOrder> attempts(UUID bookingId) {
        return transactions.execute(status -> orders.findAllByBookingIdOrderByAttemptNumberDesc(bookingId));
    }

    Online onlineBooking(LocalDateTime start) {
        var fixture = transactions.execute(status -> {
            if (agenda.get().version() < 0) {
                var hours = java.util.stream.IntStream.rangeClosed(1, 7)
                        .mapToObj(day -> new AgendaDefinition.WeeklySlot(day, LocalTime.of(9, 0), LocalTime.of(18, 0)))
                        .toList();
                agenda.replace(-1, new AgendaDefinition(hours, List.of(), 1));
            }
            var clientUser = User.registerCustomer("client-" + UUID.randomUUID() + "@example.test", null);
            entities.persist(clientUser);
            var client = new Client(clientUser, "Cliente", "Prueba", RegistrationSource.WEB);
            client.changeIdentityDocument("1234567");
            entities.persist(client);
            var user = User.createAdministrativeUser("professional-" + UUID.randomUUID() + "@example.test", null,
                    Role.COLLABORATOR);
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
            return new UUID[] { client.getId(), clientUser.getId(), offering.getId() };
        });
        var bookingId = requests.request(new BookingRequestCommand(fixture[0], fixture[2], start,
                PaymentMethod.MERCADO_PAGO, UUID.randomUUID(), PaymentChoice.FULL, null)).bookingId();
        return new Online(fixture[0], fixture[1], bookingId);
    }

    /** Corre las tareas a la vez y devuelve el resultado o la excepción de cada una. */
    @SafeVarargs
    final List<Object> race(Callable<?>... tasks) throws Exception {
        var executor = Executors.newFixedThreadPool(tasks.length);
        try {
            var start = new CountDownLatch(1);
            var futures = new ArrayList<Future<Object>>();
            for (var task : tasks) futures.add(executor.submit(() -> {
                start.await();
                try { return task.call(); } catch (Exception error) { return error; }
            }));
            start.countDown();
            var results = new ArrayList<Object>();
            for (var future : futures) results.add(future.get(60, TimeUnit.SECONDS));
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    static String baseUrl() {
        return "http://127.0.0.1:" + MERCADO_PAGO.getAddress().getPort();
    }

    /**
     * Mercado Pago simulado: registra clave y cuerpo de cada POST /v1/orders. Con la misma clave devuelve la misma
     * orden (idempotencia). Si loseResponses está activo, recibe la solicitud y corta la conexión sin responder.
     */
    private static HttpServer startServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/orders", exchange -> {
                var key = exchange.getRequestHeaders().getFirst("X-Idempotency-Key");
                var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                RECEIVED.add(new Received(key, body));
                if (loseResponses) {
                    exchange.close();
                    return;
                }
                var id = ORDERS_BY_KEY.computeIfAbsent(key, ignored -> "ORDTST" + UUID.randomUUID().toString()
                        .replace("-", "").substring(0, 20).toUpperCase());
                respond(exchange, 201, "{\"id\":\"" + id + "\",\"checkout_url\":"
                        + "\"https://www.mercadopago.com.uy/checkout/v1/redirect?order_id=" + id + "\"}");
            });
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return server;
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
