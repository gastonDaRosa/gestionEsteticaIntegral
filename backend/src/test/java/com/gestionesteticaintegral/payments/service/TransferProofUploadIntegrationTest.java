package com.gestionesteticaintegral.payments.service;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    @Autowired PaymentProofRepository proofs;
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
        return requests.request(new BookingRequestCommand(fixture.clientId(), fixture.offeringId(),
                fixture.startsAt(), PaymentMethod.BANK_TRANSFER, UUID.randomUUID(), null, null)).bookingId();
    }

    private UUID ownerOf(Fixture fixture) {
        return transactions.execute(status -> entities.find(Client.class, fixture.clientId()).getUser().getId());
    }

    private String tokenOf(Fixture fixture) {
        return transactions.execute(status -> jwt.generateToken(entities.find(Client.class, fixture.clientId()).getUser()));
    }

    private Fixture fixture(LocalDateTime start) {
        var price = new BigDecimal("1000.00");
        var deposit = new BigDecimal("200.00");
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
                    PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, deposit, true, false, false, price));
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
