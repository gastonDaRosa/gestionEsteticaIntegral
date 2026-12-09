package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.gestionesteticaintegral.bookings.dto.StaffBookingRegistration.Request;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.payments.service.StaffBookingPaymentService;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

import jakarta.persistence.EntityManager;

class StaffBookingRegistrationTest {
    @ParameterizedTest
    @ValueSource(ints = {0, 200, 1000})
    void confirmsAgainstTheEffectivePaymentAndRejectsAnIncorrectAttestation(int required) {
        var start = DomainFixtures.START;
        var zone = ZoneId.of("America/Montevideo");
        var clock = Clock.fixed(start.minusDays(3).atZone(zone).toInstant(), zone);
        var amount = BigDecimal.valueOf(required);
        var treatment = new TreatmentService("Facial", 60, BigDecimal.valueOf(1000), amount);
        treatment.publish();
        var offering = new ProfessionalService(DomainFixtures.professional(), treatment, AvailabilityMode.GENERAL);
        var client = DomainFixtures.client(DomainFixtures.customer());
        var actor = DomainFixtures.staff(Role.ADMIN);
        var clientId = UUID.randomUUID();
        var actorId = UUID.randomUUID();
        var offeringId = UUID.randomUUID();
        ReflectionTestUtils.setField(client, "id", clientId);
        ReflectionTestUtils.setField(offering, "id", offeringId);
        var bookings = mock(BookingRepository.class);
        var clients = mock(ClientRepository.class);
        var users = mock(UserRepository.class);
        var offerings = mock(ProfessionalServiceRepository.class);
        var agenda = mock(AgendaService.class);
        var payments = mock(PaymentRepository.class);
        var auditLogs = mock(AuditLogRepository.class);
        var service = new StaffBookingRegistrationService(bookings, clients, users, offerings, auditLogs, agenda,
                new StaffBookingPaymentService(payments), mock(EntityManager.class), clock);
        when(clients.lockById(clientId)).thenReturn(Optional.of(client));
        when(users.findById(actorId)).thenReturn(Optional.of(actor));
        when(offerings.findById(offeringId)).thenReturn(Optional.of(offering));
        when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(call -> {
            var booking = call.<Booking>getArgument(0);
            ReflectionTestUtils.setField(booking, "id", UUID.randomUUID());
            assertThat(booking.getHeldUntil()).isNull();
            assertThat(booking.getPaymentMethod()).isEqualTo(required > 0 ? PaymentMethod.CASH : PaymentMethod.NO_UPFRONT);
            return booking;
        });

        assertThatThrownBy(() -> service.register(actorId,
                new Request(clientId, offeringId, start, 0L, UUID.randomUUID(), required == 0)))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        error -> assertThat(error.getCode()).isEqualTo("INVALID_CASH_RECEIPT"));
        verifyNoInteractions(payments, auditLogs);

        var result = service.register(actorId,
                new Request(clientId, offeringId, start, 0L, UUID.randomUUID(), required > 0));

        assertThat(result.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(result.paymentStatus()).isEqualTo(required > 0 ? PaymentStatus.APPROVED : null);
        if (required == 0) verifyNoInteractions(payments);
    }
}
