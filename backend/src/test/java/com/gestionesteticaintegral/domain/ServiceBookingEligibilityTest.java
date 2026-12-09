package com.gestionesteticaintegral.domain;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ServiceBookingEligibilityTest {
    @Test
    void blocksNewBookingsForDraftAndInactiveServicesButKeepsExistingBookings() {
        var customer = new Client(User.registerCustomer("client@example.test", null), "Ana", "Prueba", RegistrationSource.WEB);
        var professional = new Professional(User.createAdministrativeUser("staff@example.test", null, Role.ADMIN), "Profesional");
        var service = new TreatmentService("Facial", 60, BigDecimal.TEN, BigDecimal.ONE);
        var offering = new ProfessionalService(professional, service, AvailabilityMode.GENERAL);
        var start = LocalDateTime.of(2035, 6, 10, 10, 0);
        Runnable withVoucher = () -> Booking.requestWithVoucher(customer, offering, start, start.plusHours(1), BigDecimal.TEN);
        Runnable withPayment = () -> Booking.requestWithPayment(customer, offering, start, start.plusHours(1),
                LocalDateTime.now().plusDays(1), BigDecimal.TEN, BigDecimal.ONE, PaymentMethod.CASH);
        assertThatIllegalArgumentException().isThrownBy(withVoucher::run);
        assertThatIllegalArgumentException().isThrownBy(withPayment::run);
        service.publish();
        var booking = Booking.requestWithPayment(customer, offering, start, start.plusHours(1),
                LocalDateTime.now().plusDays(1), BigDecimal.TEN, BigDecimal.ONE, PaymentMethod.CASH);
        service.deactivate();
        assertThatIllegalArgumentException().isThrownBy(withVoucher::run);
        assertThatIllegalArgumentException().isThrownBy(withPayment::run);
        booking.confirm();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        service.publish();
        assertThatCode(withVoucher::run).doesNotThrowAnyException();
        offering.disable();
        assertThatIllegalArgumentException().isThrownBy(withVoucher::run);
    }
}
