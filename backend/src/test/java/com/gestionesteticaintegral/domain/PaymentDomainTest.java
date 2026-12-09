package com.gestionesteticaintegral.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

class PaymentDomainTest {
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
                new BigDecimal("200.00"), PaymentMethod.BANK_TRANSFER);
    }

    @Test
    void depositAndBalanceUseSnapshotAndOriginalMethod() {
        Booking booking = booking();
        Payment deposit = Payment.forBooking(booking, PaymentPurpose.DEPOSIT,
                new BigDecimal("200.00"), START.minusDays(1));
        assertEquals(PaymentMethod.BANK_TRANSFER, deposit.getMethod());
        Payment balance = Payment.forBooking(booking, PaymentPurpose.BALANCE,
                new BigDecimal("800.00"), START);
        assertEquals(PaymentPurpose.BALANCE, balance.getPurpose());
        assertThrows(IllegalArgumentException.class,
                () -> Payment.forBooking(booking, PaymentPurpose.BALANCE,
                        new BigDecimal("700.00"), START));
    }

    @Test
    void latePaymentFollowUpRunsFromSlotRelease() {
        Booking booking = booking();
        LocalDateTime releasedAt = START.minusHours(23);
        booking.expire(releasedAt);
        Payment payment = Payment.forBooking(booking, PaymentPurpose.FULL,
                new BigDecimal("1000.00"), START.minusDays(1));
        payment.approve(releasedAt.plusHours(6), "approved-late");
        payment.markApprovedButBlocked("The original slot is now occupied");
        LatePaymentIncident incident = new LatePaymentIncident(payment,
                "The original slot is now occupied", releasedAt.plusHours(6), releasedAt);
        assertEquals(releasedAt.plusHours(72), incident.getFollowUpDueAt());
        incident.markOverdue(releasedAt.plusHours(72));
        assertEquals(LatePaymentIncidentStatus.OVERDUE, incident.getStatus());
    }
}
