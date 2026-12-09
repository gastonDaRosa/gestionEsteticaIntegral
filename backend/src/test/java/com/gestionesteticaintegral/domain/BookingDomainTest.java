package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

class BookingDomainTest {
    private static final LocalDateTime START = DomainFixtures.START;

    private Booking booking() {
        Client client = new Client(User.registerCustomer(null, "+59899123456"),
                "Ana", "Pérez", RegistrationSource.WEB);
        User account = User.createAdministrativeUser("staff@example.com", null, Role.COLLABORATOR);
        Professional professional = new Professional(account, "Profesional");
        TreatmentService service = new TreatmentService("Facial", 60,
                new BigDecimal("1000.00"), new BigDecimal("200.00"));
        service.publish();
        ProfessionalService offering = new ProfessionalService(professional, service,
                AvailabilityMode.GENERAL);
        return Booking.requestWithPayment(client, offering, START, START.plusHours(1),
                START.minusDays(1), new BigDecimal("1000.00"),
                new BigDecimal("200.00"), PaymentMethod.MERCADO_PAGO);
    }

    @Test
    void noShowRequiresProfessionalConfirmation() {
        Booking booking = booking();
        booking.confirm();
        booking.awaitAttendanceConfirmation(START.plusHours(1));
        assertEquals(BookingStatus.PENDING_ATTENDANCE_CONFIRMATION, booking.getStatus());
        new Attendance(booking, AttendanceOutcome.NO_SHOW, START.plusHours(2));
        assertEquals(BookingStatus.NO_SHOW, booking.getStatus());
        assertThrows(IllegalStateException.class,
                () -> new Attendance(booking, AttendanceOutcome.ATTENDED, START.plusHours(2)));
    }

    @Test
    void lateAndRepeatedClientCancellationsConsumeVoucherSession() {
        Booking booking = booking();
        assertEquals(BookingCancellationPolicy.VoucherSessionEffect.CONSUME,
                BookingCancellationPolicy.decideVoucherSessionEffect(booking,
                        BookingCancellationPolicy.Initiator.CLIENT,
                        START.minusHours(23), false, null));
        assertEquals(BookingCancellationPolicy.VoucherSessionEffect.RELEASE,
                BookingCancellationPolicy.decideVoucherSessionEffect(booking,
                        BookingCancellationPolicy.Initiator.CLIENT,
                        START.minusHours(24), false, null));
        assertEquals(BookingCancellationPolicy.VoucherSessionEffect.CONSUME,
                BookingCancellationPolicy.decideVoucherSessionEffect(booking,
                        BookingCancellationPolicy.Initiator.CLIENT,
                        START.minusDays(2), true, null));
    }

    @Test
    void expiredBookingNeedsAvailabilityRevalidationBeforeConfirmation() {
        Booking booking = booking();
        booking.expire(START.minusHours(23));
        assertEquals(BookingStatus.EXPIRED, booking.getStatus());
        assertThrows(IllegalStateException.class, booking::confirm);
        booking.confirmExpiredAfterAvailabilityCheck();
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
    }
}
