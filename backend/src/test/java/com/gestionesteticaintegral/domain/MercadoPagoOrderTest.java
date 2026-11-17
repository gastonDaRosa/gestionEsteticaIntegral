package com.gestionesteticaintegral.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class MercadoPagoOrderTest {
    @Test
    void retryKeepsOneCheckoutAndRejectsAnotherOrderForTheSameBooking() {
        Booking booking = mock(Booking.class);
        Payment payment = mock(Payment.class);
        when(booking.getId()).thenReturn(UUID.randomUUID());
        var offering = mock(ProfessionalService.class);
        var treatment = mock(TreatmentService.class);
        when(booking.getProfessionalService()).thenReturn(offering);
        when(offering.getTreatmentService()).thenReturn(treatment);
        when(treatment.getName()).thenReturn("Facial");
        when(booking.getHeldUntil()).thenReturn(LocalDateTime.now().plusHours(12));
        when(booking.getPaymentMethod()).thenReturn(PaymentMethod.MERCADO_PAGO);
        when(payment.getBooking()).thenReturn(booking);
        when(payment.getMethod()).thenReturn(PaymentMethod.MERCADO_PAGO);
        when(payment.getPurpose()).thenReturn(PaymentPurpose.FULL);
        when(payment.getStatus()).thenReturn(PaymentStatus.PENDING);
        when(payment.getAmount()).thenReturn(new BigDecimal("1250.00"));
        when(booking.getRequestedPaymentAmount()).thenReturn(new BigDecimal("1250.00"));

        UUID key = UUID.randomUUID();
        MercadoPagoOrder order = new MercadoPagoOrder(
                booking, payment, key, "UYU", LocalDateTime.now());
        order.recordCheckout("ORDTST-123", "https://www.mercadopago.com.uy/checkout/123");
        order.recordCheckout("ORDTST-123", "https://www.mercadopago.com.uy/checkout/123");

        assertThat(order.isReady()).isTrue();
        assertThat(order.getIdempotencyKey()).isEqualTo(key);
        assertThat(order.getExternalReference()).isEqualTo(booking.getId().toString());
        assertThat(order.getAmount()).isEqualByComparingTo("1250.00");
        assertThat(order.getCurrency()).isEqualTo("UYU");
        assertThatThrownBy(() -> order.recordCheckout("ORDTST-456",
                "https://www.mercadopago.com.uy/checkout/456"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test void depositOrderMustMatchTheChosenAmount() {
        var booking = mock(Booking.class);
        var payment = mock(Payment.class);
        when(booking.getId()).thenReturn(UUID.randomUUID());
        var offering = mock(ProfessionalService.class);
        var treatment = mock(TreatmentService.class);
        when(booking.getProfessionalService()).thenReturn(offering);
        when(offering.getTreatmentService()).thenReturn(treatment);
        when(treatment.getName()).thenReturn("Facial");
        when(booking.getHeldUntil()).thenReturn(LocalDateTime.now().plusHours(12));
        when(booking.getPaymentMethod()).thenReturn(PaymentMethod.MERCADO_PAGO);
        when(booking.getRequestedPaymentAmount()).thenReturn(new BigDecimal("200"));
        when(payment.getBooking()).thenReturn(booking);
        when(payment.getMethod()).thenReturn(PaymentMethod.MERCADO_PAGO);
        when(payment.getPurpose()).thenReturn(PaymentPurpose.DEPOSIT);
        when(payment.getStatus()).thenReturn(PaymentStatus.PENDING);
        when(payment.getAmount()).thenReturn(new BigDecimal("200"));
        assertThat(new MercadoPagoOrder(booking, payment, UUID.randomUUID(), "UYU", LocalDateTime.now()).getAmount())
                .isEqualByComparingTo("200");
        when(payment.getAmount()).thenReturn(new BigDecimal("1000"));
        assertThatThrownBy(() -> new MercadoPagoOrder(booking, payment, UUID.randomUUID(), "UYU", LocalDateTime.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesAnOrderForAnotherPaymentMethod() {
        Booking booking = mock(Booking.class);
        Payment payment = mock(Payment.class);
        when(booking.getId()).thenReturn(UUID.randomUUID());
        var offering = mock(ProfessionalService.class);
        var treatment = mock(TreatmentService.class);
        when(booking.getProfessionalService()).thenReturn(offering);
        when(offering.getTreatmentService()).thenReturn(treatment);
        when(treatment.getName()).thenReturn("Facial");
        when(booking.getHeldUntil()).thenReturn(LocalDateTime.now().plusHours(12));
        when(booking.getPaymentMethod()).thenReturn(PaymentMethod.BANK_TRANSFER);
        when(payment.getBooking()).thenReturn(booking);
        when(payment.getMethod()).thenReturn(PaymentMethod.BANK_TRANSFER);
        when(payment.getPurpose()).thenReturn(PaymentPurpose.FULL);
        when(payment.getStatus()).thenReturn(PaymentStatus.PENDING);
        when(payment.getAmount()).thenReturn(new BigDecimal("1250.00"));

        assertThatThrownBy(() -> new MercadoPagoOrder(
                booking, payment, UUID.randomUUID(), "UYU", LocalDateTime.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
