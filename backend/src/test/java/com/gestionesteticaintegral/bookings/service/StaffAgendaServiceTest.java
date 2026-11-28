package com.gestionesteticaintegral.bookings.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentPurpose;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.repository.ProfessionalBlockRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

class StaffAgendaServiceTest {
    @Test
    void returnsEffectiveExpiryAndIndependentPaymentStatusWithoutChangingTheBooking() {
        var now = DomainFixtures.START.minusDays(1);
        var zone = ZoneId.of("America/Montevideo");
        var clock = Clock.fixed(now.atZone(zone).toInstant(), zone);
        var bookings = mock(BookingRepository.class);
        var payments = mock(PaymentRepository.class);
        var service = new StaffAgendaService(mock(StaffBookingService.class), bookings, mock(AgendaService.class),
                mock(ProfessionalServiceRepository.class), mock(ProfessionalBlockRepository.class), payments,
                mock(MercadoPagoOrderRepository.class), mock(PaymentProofRepository.class), clock);
        var offering = DomainFixtures.offering();
        var treatment = offering.getTreatmentService();
        treatment.publish();
        var start = DomainFixtures.START;
        var booking = Booking.requestWithPayment(DomainFixtures.client(DomainFixtures.customer()), offering,
                start, start.plusHours(1), now, treatment.getCurrentPrice(), BigDecimal.ZERO,
                PaymentMethod.CASH, UUID.randomUUID(), "prueba", now.minusHours(1));
        var payment = Payment.forBooking(booking, PaymentPurpose.FULL, booking.getAgreedPrice(), now.minusHours(1));
        var id = UUID.randomUUID();
        when(bookings.findAgendaDetail(id, null)).thenReturn(Optional.of(booking));
        when(payments.findByBookingIdOrderByCreatedAtDesc(id)).thenReturn(List.of(payment));

        var detail = service.detail(UUID.randomUUID(), Role.ADMIN, id);

        assertThat(detail.entry().status()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(detail.entry().held()).isFalse();
        assertThat(detail.paymentStatus()).isEqualTo(PaymentStatus.PENDING_COLLECTION);
        assertThat(detail.canCancel()).isFalse();
        assertThat(detail.canResolvePending()).isFalse();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING_CASH_APPROVAL);
    }
}
