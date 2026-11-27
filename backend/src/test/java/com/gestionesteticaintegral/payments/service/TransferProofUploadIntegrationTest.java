package com.gestionesteticaintegral.payments.service;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.bookings.service.BookingRequestService;
import com.gestionesteticaintegral.domain.AgendaDefinition;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.DepositType;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentConditions;
import com.gestionesteticaintegral.domain.PaymentMethod;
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
import com.gestionesteticaintegral.payments.dto.TransferReviewPending;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.repository.PaymentSettingsRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;
import com.gestionesteticaintegral.support.fixtures.TransferProofSamples;

import jakarta.persistence.EntityManager;

/**
 * Carga de comprobantes con contenido real: los rechazos no dejan rastros y la clienta puede
 * reintentar. Usa un servidor HTTP real porque MockMvc no aplica los límites multipart de Tomcat.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "management.health.mail.enabled=false")
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TransferProofUploadIntegrationTest {
    @LocalServerPort int port;
    @Autowired TransferProofService transferProofs;
    @Autowired TransferReviewService transferReviews;
    @Autowired BookingRequestService requests;
    @Autowired BankTransferSettingsService transferSettings;
    @Autowired PaymentSettingsRepository paymentSettings;
    @Autowired BookingRepository bookings;
    @Autowired PaymentRepository payments;
    @MockitoSpyBean PaymentProofRepository proofs;
    @Autowired AgendaService agenda;
    @Autowired JwtService jwt;
    @Autowired EntityManager entities;
    @Autowired TransactionTemplate transactions;
    private final HttpClient http = HttpClient.newHttpClient();

    private record Fixture(UUID clientId, UUID offeringId, LocalDateTime startsAt) { }

    private record Rejection(String code, MockMultipartFile file) { }

    @BeforeEach void enableBankTransfers() {
        transferSettings.update(new BankTransferSettingsDetails(true,
                "Banco de prueba", "Estética", "Cuenta corriente", "12345", "UYU", ""));
        transactions.executeWithoutResult(status -> paymentSettings.lockCurrent().orElseThrow()
                .update(true, true, false, 12, 24));
    }

    @Test void rejectedProofsLeaveNoTraceAndTheClientCanRetry(@TempDir Path directory) throws Exception {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var fixture = fixture(LocalDateTime.of(2036, 3, 3, 10, 0));
        UUID bookingId = request(fixture);
        UUID owner = ownerOf(fixture);
        var heldUntil = bookings.findById(bookingId).orElseThrow().getHeldUntil();
        long proofsBefore = proofs.count();

        var rejected = List.of(
                new Rejection("INVALID_PROOF", file("vacio.pdf", "application/pdf", new byte[0])),
                new Rejection("PROOF_UNREADABLE", file("cabecera.png", "image/png",
                        new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})),
                new Rejection("PROOF_UNREADABLE", file("cortado.pdf", "application/pdf",
                        TransferProofSamples.truncated(TransferProofSamples.pdf(), 0.6))),
                new Rejection("INVALID_PROOF", file("comprobante.pdf", "application/pdf",
                        "Transferencia realizada".getBytes(UTF_8))),
                new Rejection("PROOF_PASSWORD_PROTECTED", file("protegido.pdf", "application/pdf",
                        TransferProofSamples.pdfWithOpenPassword())),
                new Rejection("FILE_TOO_LARGE", file("grande.png", "image/png", Arrays.copyOf(
                        TransferProofSamples.png(), (int) TransferProofValidator.MAX_BYTES + 1))));
        for (var rejection : rejected) {
            assertThatThrownBy(() -> transferProofs.upload(owner, bookingId, rejection.file()))
                    .as(rejection.file().getOriginalFilename())
                    .isInstanceOfSatisfying(BusinessRuleException.class,
                            error -> assertThat(error.getCode()).isEqualTo(rejection.code()));
            var booking = bookings.findById(bookingId).orElseThrow();
            assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
            assertThat(booking.getHeldUntil()).isEqualTo(heldUntil);
            assertThat(payments.findByBookingIdOrderByCreatedAtDesc(bookingId)).isEmpty();
            assertThat(proofs.count()).isEqualTo(proofsBefore);
            try (Stream<Path> stored = Files.list(directory)) {
                assertThat(stored).as("sin archivos definitivos").isEmpty();
            }
        }

        // La propiedad de la reserva se sigue verificando antes que el contenido.
        UUID stranger = ownerOf(fixture(LocalDateTime.of(2036, 3, 3, 12, 0)));
        assertThatThrownBy(() -> transferProofs.upload(stranger, bookingId,
                file("cabecera.png", "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G'})))
                .isInstanceOf(ResourceNotFoundException.class);

        byte[] valid = TransferProofSamples.pdf();
        var receipt = transferProofs.upload(owner, bookingId, file("comprobante.pdf", "application/pdf", valid));

        assertThat(receipt.bookingStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        Path stored = Path.of(proofs.findById(receipt.proofId()).orElseThrow().getFileReference());
        assertThat(stored.getParent()).isEqualTo(directory.toAbsolutePath().normalize());
        assertThat(stored.getFileName().toString()).endsWith(".pdf");
        assertThat(Files.readAllBytes(stored)).isEqualTo(valid);
        assertThat(payments.findByBookingIdOrderByCreatedAtDesc(bookingId)).singleElement()
                .extracting(Payment::getStatus).isEqualTo(PaymentStatus.PENDING_VALIDATION);
        assertThat(transferReviews.pending()).extracting(TransferReviewPending::proofId).contains(receipt.proofId());
    }

    @Test void httpUploadAcceptsTenMebibytesAndExplainsRejectionsInSpanish(@TempDir Path directory) throws Exception {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var atLimit = fixture(LocalDateTime.of(2036, 3, 4, 10, 0));
        UUID atLimitBooking = request(atLimit);
        byte[] tenMebibytes = TransferProofSamples.pngOfExactSize(TransferProofValidator.MAX_BYTES);

        // El nombre y el tipo que manda el navegador no deciden el formato: se guarda como PNG.
        var accepted = upload(atLimitBooking, tokenOf(atLimit), "comprobante.pdf", "application/pdf", tenMebibytes);

        assertThat(accepted.statusCode()).isEqualTo(200);
        assertThat(accepted.body()).contains("PENDING_TRANSFER_VALIDATION");
        try (Stream<Path> stored = Files.list(directory)) {
            Path file = stored.collect(java.util.stream.Collectors.toList()).getFirst();
            assertThat(file.getFileName().toString()).endsWith(".png");
            assertThat(Files.readAllBytes(file)).isEqualTo(tenMebibytes);
        }

        var retried = fixture(LocalDateTime.of(2036, 3, 4, 12, 0));
        UUID retriedBooking = request(retried);
        String token = tokenOf(retried);
        var tooLarge = upload(retriedBooking, token, "grande.png", "image/png",
                Arrays.copyOf(tenMebibytes, (int) TransferProofValidator.MAX_BYTES + 1));
        var corrupt = upload(retriedBooking, token, "comprobante.pdf", "application/pdf",
                TransferProofSamples.truncated(TransferProofSamples.pdf(), 0.6));

        assertThat(tooLarge.statusCode()).isEqualTo(413);
        assertThat(tooLarge.body()).contains("\"code\":\"FILE_TOO_LARGE\"", "pesa más de 10 MB");
        assertThat(corrupt.statusCode()).isEqualTo(422);
        assertThat(corrupt.body()).contains("\"code\":\"PROOF_UNREADABLE\"", "dañado o incompleto")
                .doesNotContain(directory.toString(), "Exception");
        assertThat(bookings.findById(retriedBooking).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);

        var valid = upload(retriedBooking, token, "foto.jpg", "image/jpeg", TransferProofSamples.jpeg());
        assertThat(valid.statusCode()).isEqualTo(200);
        assertThat(bookings.findById(retriedBooking).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
    }

    /** Si no se puede escribir el archivo, no se crea nada y la reserva queda como estaba. */
    @Test void storageFailureLeavesTheBookingAsItWas(@TempDir Path directory) throws Exception {
        // Una ruta ocupada por un archivo común: no se puede crear la carpeta de comprobantes.
        Path blocked = Files.writeString(directory.resolve("ocupado"), "no es una carpeta");
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", blocked.toString());
        var fixture = fixture(LocalDateTime.of(2036, 3, 5, 10, 0));
        UUID bookingId = request(fixture);
        UUID owner = ownerOf(fixture);
        var before = snapshot(bookingId, directory);

        assertThatThrownBy(() -> transferProofs.upload(owner, bookingId,
                file("comprobante.png", "image/png", TransferProofSamples.png())))
                .isInstanceOf(IllegalStateException.class);

        assertThat(snapshot(bookingId, directory)).isEqualTo(before);
        assertThat(Files.readString(blocked)).isEqualTo("no es una carpeta");
    }

    /** Si falla la base después de escribir el archivo, se revierte todo y el archivo se borra. */
    @Test void persistenceFailureRollsBackAndRemovesTheStoredFile(@TempDir Path directory) throws Exception {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        var fixture = fixture(LocalDateTime.of(2036, 3, 5, 12, 0));
        UUID bookingId = request(fixture);
        UUID owner = ownerOf(fixture);
        var before = snapshot(bookingId, directory);
        doThrow(new org.springframework.dao.DataIntegrityViolationException("fallo simulado"))
                .when(proofs).saveAndFlush(any());
        try {
            assertThatThrownBy(() -> transferProofs.upload(owner, bookingId,
                    file("comprobante.pdf", "application/pdf", TransferProofSamples.pdf())))
                    .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        } finally {
            reset(proofs);
        }

        assertThat(snapshot(bookingId, directory)).isEqualTo(before);

        // La clienta puede reintentar y esta vez la reserva queda en revisión.
        var receipt = transferProofs.upload(owner, bookingId,
                file("comprobante.pdf", "application/pdf", TransferProofSamples.pdf()));
        assertThat(receipt.bookingStatus()).isEqualTo(BookingStatus.PENDING_TRANSFER_VALIDATION);
        assertThat(snapshot(bookingId, directory).files()).hasSize(1);
    }

    /** Reservas vencidas, con otro medio de pago o con un comprobante ya enviado: se rechazan sin efectos. */
    @Test void notAllowedUploadsAreRejectedWithoutSideEffects(@TempDir Path directory) throws Exception {
        ReflectionTestUtils.setField(transferProofs, "storageDirectory", directory.toString());
        byte[] valid = TransferProofSamples.png();

        var expiredFixture = fixture(LocalDateTime.of(2036, 3, 6, 10, 0));
        UUID expired = request(expiredFixture);
        transactions.executeWithoutResult(status -> entities.createQuery(
                        "update Booking b set b.heldUntil = :past where b.id = :id")
                .setParameter("past", LocalDateTime.now().minusDays(1)).setParameter("id", expired).executeUpdate());
        var expiredBefore = snapshot(expired, directory);
        assertThatThrownBy(() -> transferProofs.upload(ownerOf(expiredFixture), expired, file("c.png", "image/png", valid)))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> {
                            assertThat(error.getCode()).isEqualTo("TRANSFER_HOLD_EXPIRED");
                            // Texto visible para la clienta: sin caracteres mal codificados.
                            assertThat(error.getMessage()).isEqualTo("El plazo para presentar el comprobante venció");
                        });
        assertThat(snapshot(expired, directory)).isEqualTo(expiredBefore);

        var cashFixture = fixture(LocalDateTime.of(2036, 3, 6, 12, 0), true);
        UUID cash = request(cashFixture, PaymentMethod.CASH);
        var cashBefore = snapshot(cash, directory);
        assertThatThrownBy(() -> transferProofs.upload(ownerOf(cashFixture), cash, file("c.png", "image/png", valid)))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("TRANSFER_PROOF_NOT_ALLOWED"));
        assertThat(snapshot(cash, directory)).isEqualTo(cashBefore);

        // Una segunda carga sobre la misma reserva no reemplaza ni suma comprobantes.
        var repeatedFixture = fixture(LocalDateTime.of(2036, 3, 6, 14, 0));
        UUID repeated = request(repeatedFixture);
        UUID owner = ownerOf(repeatedFixture);
        var first = transferProofs.upload(owner, repeated, file("c.png", "image/png", valid));
        var afterFirst = snapshot(repeated, directory);
        assertThatThrownBy(() -> transferProofs.upload(owner, repeated,
                file("otro.pdf", "application/pdf", TransferProofSamples.pdf())))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("TRANSFER_PROOF_NOT_ALLOWED"));
        assertThat(snapshot(repeated, directory)).isEqualTo(afterFirst);
        assertThat(proofs.findById(first.proofId())).isPresent();
    }

    private HttpResponse<String> upload(UUID bookingId, String token, String name, String type, byte[] content)
            throws Exception {
        String boundary = "comprobante-" + UUID.randomUUID();
        var body = new ByteArrayOutputStream();
        body.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + name + "\"\r\nContent-Type: " + type + "\r\n\r\n").getBytes(UTF_8));
        body.writeBytes(content);
        body.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(UTF_8));
        var request = HttpRequest.newBuilder(URI.create(
                        "http://localhost:" + port + "/api/v1/bookings/" + bookingId + "/transfer-proof"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
    }

    private static MockMultipartFile file(String name, String type, byte[] content) {
        return new MockMultipartFile("file", name, type, content);
    }

    private UUID request(Fixture fixture) {
        return request(fixture, PaymentMethod.BANK_TRANSFER);
    }

    private UUID request(Fixture fixture, PaymentMethod method) {
        return requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), method, UUID.randomUUID(), null, null)).bookingId();
    }

    /** Estado observable de una reserva, sus pagos, los comprobantes y los archivos guardados. */
    private record Snapshot(BookingStatus status, LocalDateTime heldUntil, int payments, long proofs, List<Path> files) { }

    private Snapshot snapshot(UUID bookingId, Path directory) throws Exception {
        var booking = bookings.findById(bookingId).orElseThrow();
        List<Path> files = List.of();
        if (Files.isDirectory(directory)) {
            try (Stream<Path> stored = Files.list(directory)) {
                files = stored.sorted().toList();
            }
        }
        return new Snapshot(booking.getStatus(), booking.getHeldUntil(),
                payments.findByBookingIdOrderByCreatedAtDesc(bookingId).size(), proofs.count(), files);
    }

    private UUID ownerOf(Fixture fixture) {
        return transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
    }

    private String tokenOf(Fixture fixture) {
        return transactions.execute(status -> jwt.generateToken(entities.find(Client.class, fixture.clientId()).getUser()));
    }

    private Fixture fixture(LocalDateTime start) {
        return fixture(start, false);
    }

    private Fixture fixture(LocalDateTime start, boolean cashEnabled) {
        var price = new BigDecimal("1000.00");
        // El efectivo al asistir solo se ofrece sin seña previa.
        var deposit = cashEnabled ? new BigDecimal("0.00") : new BigDecimal("200.00");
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
            var professionalUser = User.createAdministrativeUser(
                    "professional-" + UUID.randomUUID() + "@example.test", null, Role.COLLABORATOR);
            entities.persist(professionalUser);
            var professional = new Professional(professionalUser, "Profesional de prueba");
            entities.persist(professional);
            var treatment = new TreatmentService("Tratamiento de prueba", 60, price, deposit);
            treatment.configurePaymentConditions(new PaymentConditions(
                    PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, deposit, true, cashEnabled, false, price));
            treatment.publish();
            entities.persist(treatment);
            var offering = new ProfessionalService(professional, treatment, AvailabilityMode.GENERAL);
            entities.persist(offering);
            entities.persist(new ProfessionalAvailability(professional, start.getDayOfWeek(),
                    LocalTime.of(9, 0), LocalTime.of(18, 0), start.toLocalDate(), start.toLocalDate()));
            entities.flush();
            return new Fixture(client.getId(), offering.getId(), start);
        });
    }
}
