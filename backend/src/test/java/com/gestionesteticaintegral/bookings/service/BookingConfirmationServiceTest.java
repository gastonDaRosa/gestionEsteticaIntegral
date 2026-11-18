package com.gestionesteticaintegral.bookings.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.gestionesteticaintegral.bookings.event.BookingConfirmedEvent;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;
import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

/** CU46 – Confirmar una reserva: un test por camino del caso de uso. */
@ExtendWith(MockitoExtension.class)
class BookingConfirmationServiceTest {

    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
    /** La retención de la reserva de prueba vence en START - 1 día. */
    private static final Clock HOLD_VALID = clockAt(DomainFixtures.START.minusDays(3));
    private static final Clock HOLD_EXPIRED = clockAt(DomainFixtures.START);

    @Mock
    private BookingRepository bookings;
    @Mock
    private AuditLogRepository auditLogs;
    @Mock
    private ApplicationEventPublisher events;

    private final UUID bookingId = UUID.randomUUID();
    private final User admin = DomainFixtures.staff(Role.ADMIN);
    private Booking booking;

    @BeforeEach
    void cashBookingAwaitingApproval() {
        TreatmentService treatment = DomainFixtures.treatment();
        treatment.publish();
        var offering = new ProfessionalService(DomainFixtures.professional(), treatment, AvailabilityMode.GENERAL);
        var start = DomainFixtures.START;
        booking = Booking.requestWithPayment(DomainFixtures.client(DomainFixtures.customer()), offering,
                start, start.plusHours(1), start.minusDays(1),
                new BigDecimal("1000.00"), BigDecimal.ZERO, PaymentMethod.CASH);
        // La reserva no pasa por la base, así que el id se asigna a mano.
        ReflectionTestUtils.setField(booking, "id", bookingId);
    }

    @Test
    void confirmsAuditsAndPublishesEvent() {
        when(bookings.lockById(bookingId)).thenReturn(Optional.of(booking));

        Booking result = service(HOLD_VALID).confirm(bookingId, ConfirmationSource.APPROVED_CASH, admin);

        assertSame(booking, result);
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());

        // Paso 6: fecha, origen y quién confirmó.
        var audit = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogs).save(audit.capture());
        assertEquals("Booking:CONFIRM", audit.getValue().getEntity());
        assertEquals(bookingId, audit.getValue().getEntityId());
        assertEquals("PENDING_CASH_APPROVAL", audit.getValue().getPreviousState());
        assertEquals("CONFIRMED:APPROVED_CASH", audit.getValue().getNewState());
        assertSame(admin, audit.getValue().getActorUser());

        // Paso 7: evento para CU49 / CU50.
        verify(events).publishEvent(new BookingConfirmedEvent(bookingId, ConfirmationSource.APPROVED_CASH));
    }

    @Test
    void secondConfirmationReturnsSameBookingWithoutAuditingAgain() {
        when(bookings.lockById(bookingId)).thenReturn(Optional.of(booking));
        var service = service(HOLD_VALID);

        service.confirm(bookingId, ConfirmationSource.APPROVED_CASH, admin);
        Booking again = service.confirm(bookingId, ConfirmationSource.APPROVED_CASH, admin);

        // A3 / RN6: ni segunda auditoría ni segundo aviso a la clienta.
        assertSame(booking, again);
        verify(auditLogs, times(1)).save(any());
        verify(events, times(1)).publishEvent(any(Object.class));
    }

    @Test
    void rejectsSourceThatDoesNotMatchPendingStatus() {
        when(bookings.lockById(bookingId)).thenReturn(Optional.of(booking));

        var error = assertThrows(BusinessRuleException.class,
                () -> service(HOLD_VALID).confirm(bookingId, ConfirmationSource.VALIDATED_TRANSFER, admin));

        // E2: no se modifica la reserva ni se audita.
        assertEquals("BOOKING_NOT_CONFIRMABLE", error.getCode());
        assertEquals(BookingStatus.PENDING_CASH_APPROVAL, booking.getStatus());
        verify(auditLogs, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void rejectsExpiredHold() {
        when(bookings.lockById(bookingId)).thenReturn(Optional.of(booking));

        var error = assertThrows(BusinessRuleException.class,
                () -> service(HOLD_EXPIRED).confirm(bookingId, ConfirmationSource.APPROVED_CASH, admin));

        // E1 / RN5: no confirma ni recupera el horario.
        assertEquals("BOOKING_HOLD_EXPIRED", error.getCode());
        assertEquals(BookingStatus.PENDING_CASH_APPROVAL, booking.getStatus());
        verify(auditLogs, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void holdEndingExactlyNowCountsAsExpired() {
        when(bookings.lockById(bookingId)).thenReturn(Optional.of(booking));
        var atDeadline = clockAt(booking.getHeldUntil());

        var error = assertThrows(BusinessRuleException.class,
                () -> service(atDeadline).confirm(bookingId, ConfirmationSource.APPROVED_CASH, admin));

        // RN7: mismo borde que usa CU44 para liberar el horario.
        assertEquals("BOOKING_HOLD_EXPIRED", error.getCode());
    }

    @Test
    void unknownBookingIsNotFound() {
        when(bookings.lockById(bookingId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service(HOLD_VALID).confirm(bookingId, ConfirmationSource.APPROVED_CASH, admin));
    }

    private BookingConfirmationService service(Clock clock) {
        return new BookingConfirmationService(bookings, clock, auditLogs, events, org.mockito.Mockito.mock(AgendaService.class));
    }

    private static Clock clockAt(LocalDateTime time) {
        return Clock.fixed(time.atZone(ZONE).toInstant(), ZONE);
    }
}
