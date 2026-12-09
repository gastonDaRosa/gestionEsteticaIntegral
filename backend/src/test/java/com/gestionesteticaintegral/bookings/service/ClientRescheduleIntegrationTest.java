package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.dto.BookingReschedule;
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
import com.gestionesteticaintegral.payments.service.MercadoPagoOrdersClient;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.NotificationRepository;
import com.gestionesteticaintegral.repository.PaymentSettingsRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import jakarta.persistence.EntityManager;

/** CU15 (#31): la clienta reprograma una reserva propia desde la web. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ClientRescheduleIntegrationTest {
    @Autowired ClientRescheduleService reschedules;
    @Autowired BookingRescheduleService staffReschedules;
    @Autowired BookingRequestService requests;
    @Autowired AgendaService agenda;
    @Autowired BankTransferSettingsService transferSettings;
    @Autowired PaymentSettingsRepository paymentSettings;
    @Autowired AuditLogRepository auditLogs;
    @Autowired NotificationRepository notifications;
    @Autowired EntityManager entities;
    @Autowired TransactionTemplate transactions;
    @Autowired Clock agendaClock;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean MercadoPagoOrdersClient mercadoPagoClient;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    private record Fixture(UUID clientId, UUID userId, UUID offeringId, UUID professionalId, LocalDateTime startsAt) { }

    @BeforeEach void enableBankTransfer() {
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco de prueba", "Estética", "Cuenta corriente", "12345", "UYU", ""));
        transactions.executeWithoutResult(status -> paymentSettings.lockCurrent().orElseThrow()
                .update(true, true, true, 12, 24));
    }

    @Test void confirmedBookingMovesCountsAuditsNotifiesAndFreesTheOldSlot() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 6, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var admin = createAdmin();
        var newStart = fixture.startsAt().withHour(14);

        var result = reschedules.rescheduleOwn(fixture.userId(), bookingId, request(fixture.startsAt(), newStart));

        assertThat(result.booking().startsAt()).isEqualTo(newStart);
        assertThat(result.booking().endsAt()).isEqualTo(newStart.plusMinutes(60));
        assertThat(result.booking().status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(result.noticeQueued()).isTrue();
        assertThat(result.booking().clientRescheduleCount()).isEqualTo(1);
        assertThat(load(bookingId).getClientRescheduleCount()).isEqualTo(1);
        assertThat(auditLogs.findByEntityId(bookingId)).extracting(AuditLog::getEntity, AuditLog::getNewState)
                .contains(org.assertj.core.groups.Tuple.tuple("Booking:RESCHEDULE",
                        newStart + "/" + newStart.plusMinutes(60) + ":CLIENT_WEB"));
        assertThat(noticesFor(bookingId)).contains("BOOKING_RESCHEDULED");
        assertThat(notifications.findAll()).anySatisfy(notice -> {
            assertThat(notice.getEventType()).isEqualTo("CLIENT_BOOKING_RESCHEDULED");
            assertThat(notice.getBooking().getId()).isEqualTo(bookingId);
            assertThat(notice.getUser().getId()).isEqualTo(admin);
        });
        // El horario viejo queda libre y otra clienta lo puede pedir.
        var again = requests.request(new BookingRequestCommand(createClient(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));
        assertThat(again.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test void pendingTransferValidationIsRescheduledAndKeepsItsHold() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 7, 10, 0));
        var bookingId = book(fixture);
        transactions.executeWithoutResult(status -> entities.find(Booking.class, bookingId).awaitTransferValidation());
        var heldUntil = load(bookingId).getHeldUntil();
        var newStart = fixture.startsAt().withHour(15);

        var result = reschedules.rescheduleOwn(fixture.userId(), bookingId, request(fixture.startsAt(), newStart));

        assertThat(result.booking().status()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        assertThat(result.booking().startsAt()).isEqualTo(newStart);
        assertThat(load(bookingId).getHeldUntil()).isEqualTo(heldUntil);
    }

    @Test void secondRescheduleIsRejectedAndTheBookingKeepsTheFirstChange() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 8, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var first = fixture.startsAt().withHour(12);
        reschedules.rescheduleOwn(fixture.userId(), bookingId, request(fixture.startsAt(), first));

        assertThatThrownBy(() -> reschedules.rescheduleOwn(fixture.userId(), bookingId,
                request(first, fixture.startsAt().withHour(16))))
                .isInstanceOfSatisfying(ConflictException.class,
                        error -> assertThat(error.getCode()).isEqualTo("RESCHEDULE_LIMIT_REACHED"));
        assertThatThrownBy(() -> reschedules.options(fixture.userId(), bookingId, fixture.startsAt().toLocalDate()))
                .isInstanceOf(ConflictException.class);
        assertThat(load(bookingId).getStartsAt()).isEqualTo(first);
        assertThat(load(bookingId).getClientRescheduleCount()).isEqualTo(1);
    }

    @Test void allowsExactlyTwentyFourHoursAndRejectsLessWithoutChangingTheBooking() {
        var exact = fixture(LocalDateTime.of(2037, 4, 9, 10, 0));
        var exactId = book(exact);
        confirm(exactId);
        // Un minuto de margen: entre que se fija el horario y se reprograma corre el reloj real.
        var exactStart = LocalDateTime.now(agendaClock).plusHours(24).plusMinutes(1).withSecond(0).withNano(0);
        moveStart(exactId, exactStart);
        assertThat(reschedules.rescheduleOwn(exact.userId(), exactId, request(exactStart, exact.startsAt()))
                .booking().startsAt()).isEqualTo(exact.startsAt());

        var late = fixture(LocalDateTime.of(2037, 4, 10, 10, 0));
        var lateId = book(late);
        confirm(lateId);
        var lateStart = LocalDateTime.now(agendaClock).plusHours(23).withSecond(0).withNano(0);
        moveStart(lateId, lateStart);
        assertThatThrownBy(() -> reschedules.rescheduleOwn(late.userId(), lateId, request(lateStart, late.startsAt())))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("RESCHEDULE_TOO_LATE"));
        assertThat(load(lateId).getStartsAt()).isEqualTo(lateStart);
        assertThat(load(lateId).getClientRescheduleCount()).isZero();
    }

    @Test void slotTakenByAnotherClientIsRejectedAndNothingChanges() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 13, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var taken = fixture.startsAt().withHour(14);
        requests.request(new BookingRequestCommand(createClient(), fixture.offeringId(),
                taken, PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null));

        assertThat(reschedules.options(fixture.userId(), bookingId, taken.toLocalDate()))
                .doesNotContain(taken, fixture.startsAt());
        assertThatThrownBy(() -> reschedules.rescheduleOwn(fixture.userId(), bookingId, request(fixture.startsAt(), taken)))
                .isInstanceOfSatisfying(ConflictException.class,
                        error -> assertThat(error.getCode()).isEqualTo("SLOT_UNAVAILABLE"));
        assertThat(load(bookingId).getStartsAt()).isEqualTo(fixture.startsAt());
        assertThat(load(bookingId).getClientRescheduleCount()).isZero();
        assertThat(auditLogs.findByEntityId(bookingId))
                .noneMatch(log -> log.getEntity().equals("Booking:RESCHEDULE"));
    }

    @Test void todayIsNeverOfferedNorAccepted() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 14, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var today = LocalDate.now(agendaClock);
        openDay(fixture.professionalId(), today);

        assertThat(reschedules.options(fixture.userId(), bookingId, today)).isEmpty();
        assertThatThrownBy(() -> reschedules.rescheduleOwn(fixture.userId(), bookingId,
                request(fixture.startsAt(), today.atTime(17, 0))))
                .isInstanceOf(ConflictException.class);
        assertThat(load(bookingId).getStartsAt()).isEqualTo(fixture.startsAt());
    }

    @Test void startOutsideTheGridOrEqualToTheCurrentOneIsRejected() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 15, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);

        assertThatThrownBy(() -> reschedules.rescheduleOwn(fixture.userId(), bookingId,
                request(fixture.startsAt(), fixture.startsAt().withHour(14).withMinute(17))))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("INVALID_RESCHEDULE_START"));
        assertThatThrownBy(() -> reschedules.rescheduleOwn(fixture.userId(), bookingId,
                request(fixture.startsAt(), fixture.startsAt())))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("INVALID_RESCHEDULE_START"));
        assertThat(load(bookingId).getClientRescheduleCount()).isZero();
    }

    @Test void anotherClientsBookingLooksLikeItDoesNotExist() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 16, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var stranger = userOf(createClient());

        assertThatThrownBy(() -> reschedules.rescheduleOwn(stranger, bookingId,
                request(fixture.startsAt(), fixture.startsAt().withHour(14))))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> reschedules.options(stranger, bookingId, fixture.startsAt().toLocalDate()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(load(bookingId).getStartsAt()).isEqualTo(fixture.startsAt());
    }

    @Test void staleExpectedStartIsRejectedAsChanged() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 17, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);

        assertThatThrownBy(() -> reschedules.rescheduleOwn(fixture.userId(), bookingId,
                request(fixture.startsAt().withHour(11), fixture.startsAt().withHour(14))))
                .isInstanceOfSatisfying(ConflictException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_CHANGED"));
        assertThat(load(bookingId).getStartsAt()).isEqualTo(fixture.startsAt());
    }

    @Test void pendingPaymentBookingCannotBeRescheduled() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 20, 10, 0));
        var bookingId = book(fixture);

        assertThatThrownBy(() -> reschedules.rescheduleOwn(fixture.userId(), bookingId,
                request(fixture.startsAt(), fixture.startsAt().withHour(14))))
                .isInstanceOfSatisfying(ConflictException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_NOT_RESCHEDULABLE"));
    }

    @Test void staffRescheduleDoesNotUseTheClientsAllowance() {
        var fixture = fixture(LocalDateTime.of(2037, 4, 21, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var byStaff = fixture.startsAt().withHour(12);
        staffReschedules.reschedule(createAdmin(), Role.ADMIN, bookingId,
                new BookingReschedule.Request(fixture.startsAt(), byStaff));
        assertThat(load(bookingId).getClientRescheduleCount()).isZero();

        var byClient = fixture.startsAt().withHour(16);
        reschedules.rescheduleOwn(fixture.userId(), bookingId, request(byStaff, byClient));

        assertThat(load(bookingId).getStartsAt()).isEqualTo(byClient);
        assertThat(load(bookingId).getClientRescheduleCount()).isEqualTo(1);
    }

    @Test void httpEndpointsListOptionsRescheduleAndMapErrors() throws Exception {
        var fixture = fixture(LocalDateTime.of(2037, 4, 22, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var token = transactions.execute(status -> jwt.generateToken(entities.find(User.class, fixture.userId())));
        var strangerToken = transactions.execute(status -> jwt.generateToken(
                entities.find(Client.class, createClient()).getUser()));
        var url = "/api/v1/bookings/" + bookingId;

        mvc.perform(get(url + "/reschedule-options").param("date", "2037-04-22")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("2037-04-22T09:00:00"));
        mvc.perform(post(url + "/reschedule").header("Authorization", "Bearer " + strangerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("2037-04-22T10:00:00", "2037-04-22T14:00:00")))
                .andExpect(status().isNotFound());
        mvc.perform(post(url + "/reschedule").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("2037-04-22T10:00:00", "2037-04-22T14:17:00")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_RESCHEDULE_START"));
        mvc.perform(post(url + "/reschedule").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("2037-04-22T10:00:00", "2037-04-22T14:00:00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.startsAt").value("2037-04-22T14:00:00"))
                .andExpect(jsonPath("$.booking.clientRescheduleCount").value(1))
                .andExpect(jsonPath("$.noticeQueued").value(true));
        mvc.perform(post(url + "/reschedule").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("2037-04-22T14:00:00", "2037-04-22T16:00:00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESCHEDULE_LIMIT_REACHED"));
        mvc.perform(post(url + "/reschedule").contentType(MediaType.APPLICATION_JSON)
                        .content(body("2037-04-22T14:00:00", "2037-04-22T16:00:00")))
                .andExpect(status().isUnauthorized());
    }

    /** Issue #37: fallo real al escribir en PostgreSQL, tanto en CU15 como en CU31. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void persistenceFailureDuringReschedulePreservesOriginalSlotAndLeavesDestinationFree(boolean administrative) {
        var fixture = fixture(LocalDateTime.of(2037, 5, administrative ? 5 : 4, 10, 0));
        var bookingId = book(fixture);
        confirm(bookingId);
        var actor = administrative ? createAdmin() : fixture.userId();
        var destination = fixture.startsAt().withHour(14);
        var before = load(bookingId);
        var beforeAudits = auditLogs.findByEntityId(bookingId).size();
        var beforeNotices = noticesFor(bookingId);

        // Solo afecta la reserva sintética de esta prueba en el contenedor efímero.
        jdbc.execute("CREATE FUNCTION qa37_fail_reschedule() RETURNS trigger AS $$ BEGIN "
                + "RAISE EXCEPTION 'QA37 simulated booking persistence failure'; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER qa37_fail_reschedule BEFORE UPDATE OF starts_at ON bookings FOR EACH ROW "
                + "WHEN (OLD.id = '" + bookingId + "') EXECUTE FUNCTION qa37_fail_reschedule()");
        try {
            assertThatThrownBy(() -> {
                if (administrative) {
                    staffReschedules.reschedule(actor, Role.ADMIN, bookingId, request(fixture.startsAt(), destination));
                } else {
                    reschedules.rescheduleOwn(actor, bookingId, request(fixture.startsAt(), destination));
                }
            }).hasStackTraceContaining("QA37 simulated booking persistence failure");
        } finally {
            jdbc.execute("DROP TRIGGER qa37_fail_reschedule ON bookings");
            jdbc.execute("DROP FUNCTION qa37_fail_reschedule()");
        }

        var after = load(bookingId);
        assertThat(after.getStartsAt()).isEqualTo(before.getStartsAt());
        assertThat(after.getEndsAt()).isEqualTo(before.getEndsAt());
        assertThat(after.getStatus()).isEqualTo(before.getStatus());
        assertThat(after.getHeldUntil()).isEqualTo(before.getHeldUntil());
        assertThat(after.getClientRescheduleCount()).isEqualTo(before.getClientRescheduleCount());
        assertThat(auditLogs.findByEntityId(bookingId)).hasSize(beforeAudits);
        assertThat(noticesFor(bookingId)).isEqualTo(beforeNotices);

        // Verificación funcional: el turno original sigue ocupado y el destino puede reservarse.
        var anotherClient = createClient();
        assertThatThrownBy(() -> requests.request(new BookingRequestCommand(anotherClient, fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(requests.request(new BookingRequestCommand(anotherClient, fixture.offeringId(),
                destination, PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null)).status())
                .isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    private static BookingReschedule.Request request(LocalDateTime expected, LocalDateTime start) {
        return new BookingReschedule.Request(expected, start);
    }

    private static String body(String expected, String start) {
        return "{\"expectedStartsAt\":\"" + expected + "\",\"startsAt\":\"" + start + "\"}";
    }

    private List<String> noticesFor(UUID bookingId) {
        return notifications.findAll().stream()
                .filter(notice -> notice.getBooking() != null && notice.getBooking().getId().equals(bookingId))
                .map(notice -> notice.getEventType()).toList();
    }

    private UUID book(Fixture fixture) {
        return requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null)).bookingId();
    }

    private void confirm(UUID bookingId) {
        transactions.executeWithoutResult(status -> entities.find(Booking.class, bookingId).confirm());
    }

    /** Mueve el turno con el método del panel, que no consume la reprogramación de la clienta. */
    private void moveStart(UUID bookingId, LocalDateTime start) {
        transactions.executeWithoutResult(status ->
                entities.find(Booking.class, bookingId).reschedule(start, start.plusMinutes(60)));
    }

    private Booking load(UUID bookingId) {
        return transactions.execute(status -> entities.find(Booking.class, bookingId));
    }

    private UUID userOf(UUID clientId) {
        return transactions.execute(status -> entities.find(Client.class, clientId).getUser().getId());
    }

    private void openDay(UUID professionalId, LocalDate date) {
        transactions.executeWithoutResult(status -> {
            entities.persist(new ProfessionalAvailability(entities.find(Professional.class, professionalId),
                    date.getDayOfWeek(), LocalTime.of(9, 0), LocalTime.of(18, 0), date, date));
        });
    }

    private static String phone() {
        return "09" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);
    }

    private UUID createAdmin() {
        return transactions.execute(status -> {
            var user = User.createAdministrativeUser("admin-" + UUID.randomUUID() + "@example.test", phone(), Role.ADMIN);
            entities.persist(user);
            return user.getId();
        });
    }

    private UUID createClient() {
        return transactions.execute(status -> {
            var user = User.registerCustomer("reschedule-" + UUID.randomUUID() + "@example.test", phone());
            entities.persist(user);
            var client = new Client(user, "Cliente", "Reprogramación", RegistrationSource.WEB);
            entities.persist(client);
            entities.flush();
            return client.getId();
        });
    }

    /** Agenda, profesional disponible todo el día del turno, servicio de 60 minutos y una clienta con teléfono. */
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
            return new Fixture(clientId, userId, offering.getId(), professional.getId(), start);
        });
    }
}
