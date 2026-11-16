package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import com.gestionesteticaintegral.bookings.dto.BookingRequestCommand;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.payments.service.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.shared.exception.*;
import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

class BookingPaymentPolicyTest {
    private final ClientRepository clients = mock(ClientRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final ProfessionalServiceRepository offerings = mock(ProfessionalServiceRepository.class);
    private final PaymentSettingsService settings = mock(PaymentSettingsService.class);
    private final MercadoPagoOrdersClient mercadoPago = mock(MercadoPagoOrdersClient.class);
    private final PaymentSettings policy = mock(PaymentSettings.class);
    private final LocalDateTime now = DomainFixtures.START.minusDays(2);
    private final Clock clock = Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private final BookingRequestService service = new BookingRequestService(clients, bookings, offerings,
            mock(AgendaService.class), settings, mercadoPago, clock, mock(EntityManager.class));
    private final Client client = DomainFixtures.client(DomainFixtures.customer());
    private final ProfessionalService offering = DomainFixtures.offering();
    private Booking saved;

    @BeforeEach void setUp() {
        ReflectionTestUtils.setField(client, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(offering, "id", UUID.randomUUID());
        offering.getTreatmentService().publish();
        when(clients.lockById(client.getId())).thenReturn(Optional.of(client));
        when(offerings.findById(offering.getId())).thenReturn(Optional.of(offering));
        when(settings.lockCurrent()).thenReturn(policy);
        when(policy.getVersion()).thenReturn(7L);
        when(policy.isMercadoPagoEnabled()).thenReturn(true);
        when(policy.isTransferEnabled()).thenReturn(true);
        when(policy.isCashEnabled()).thenReturn(true);
        when(policy.getPaymentHoldHours()).thenReturn(6);
        when(policy.getApprovalHoldHours()).thenReturn(30);
        when(mercadoPago.isConfigured()).thenReturn(true);
        when(bookings.saveAndFlush(any())).thenAnswer(call -> {
            saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });
    }

    private BookingRequestCommand command(PaymentMethod method, PaymentChoice choice, Long version, String account) {
        return new BookingRequestCommand(client.getId(), offering.getId(), DomainFixtures.START,
                method, UUID.randomUUID(), choice, 0L, version, account);
    }

    @Test void mercadoPagoChargesTheChosenDepositAndUsesTheGlobalDeadline() {
        var result = service.request(command(PaymentMethod.MERCADO_PAGO, PaymentChoice.DEPOSIT, 7L, null));
        assertThat(result.requestedPaymentAmount()).isEqualByComparingTo("200");
        assertThat(result.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(result.heldUntil()).isEqualTo(now.plusHours(6));
        assertThat(saved.getPaymentChoice()).isEqualTo(PaymentChoice.DEPOSIT);
    }

    @Test void zeroDepositWaitsForLenizasApprovalButFullPaymentDoesNot() {
        offering.getTreatmentService().configurePaymentConditions(PaymentConditions.initial(BigDecimal.ZERO, new BigDecimal("1000")));
        var noUpfront = service.request(command(PaymentMethod.NO_UPFRONT, PaymentChoice.DEPOSIT, 7L, null));
        assertThat(noUpfront.status()).isEqualTo(BookingStatus.PENDING_ADMIN_APPROVAL);
        assertThat(noUpfront.requestedPaymentAmount()).isEqualByComparingTo("0");
        assertThat(noUpfront.heldUntil()).isEqualTo(now.plusHours(30));
        var full = service.request(command(PaymentMethod.MERCADO_PAGO, PaymentChoice.FULL, 7L, null));
        assertThat(full.status()).isEqualTo(BookingStatus.PENDING_PAYMENT);
        assertThat(full.requestedPaymentAmount()).isEqualByComparingTo("1000");
    }

    @Test void deadlineNeverExceedsTheAppointmentAndCashCannotBypassADeposit() {
        when(policy.getPaymentHoldHours()).thenReturn(100);
        var result = service.request(command(PaymentMethod.MERCADO_PAGO, PaymentChoice.FULL, 7L, null));
        assertThat(result.heldUntil()).isEqualTo(DomainFixtures.START);
        assertThatThrownBy(() -> service.request(command(PaymentMethod.CASH, PaymentChoice.FULL, 7L, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test void globalChangesInvalidateThePreviewButDoNotAlterAnExistingRequest() {
        var original = command(PaymentMethod.MERCADO_PAGO, PaymentChoice.DEPOSIT, 7L, null);
        service.request(original);
        when(bookings.findByClientAndRequestKey(client.getId(), original.requestKey())).thenReturn(Optional.of(saved));
        when(policy.getVersion()).thenReturn(8L);
        when(policy.isMercadoPagoEnabled()).thenReturn(false);
        assertThat(service.request(original).bookingId()).isEqualTo(saved.getId());
        assertThatThrownBy(() -> service.request(command(PaymentMethod.MERCADO_PAGO, PaymentChoice.DEPOSIT, 7L, null)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.request(command(PaymentMethod.MERCADO_PAGO, PaymentChoice.DEPOSIT, 8L, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test void transferCapturesTheSelectedAccountAndIgnoresLaterAccountEdits() {
        var account = BankTransferSettings.forAccount("ACCOUNT_1");
        account.update("Banco", "Leniza", "CA", "222", "UYU", "Referencia");
        when(settings.accounts()).thenReturn(List.of(account));
        service.request(command(PaymentMethod.BANK_TRANSFER, PaymentChoice.DEPOSIT, 7L, "ACCOUNT_1"));
        account.update("Otro banco", "Leniza", "CA", "333", "UYU", "");
        assertThat(saved.getTransferAccountNumber()).isEqualTo("222");
        assertThatThrownBy(() -> service.request(command(PaymentMethod.BANK_TRANSFER, PaymentChoice.DEPOSIT, 7L, "missing")))
                .isInstanceOf(BusinessRuleException.class);
    }
}
