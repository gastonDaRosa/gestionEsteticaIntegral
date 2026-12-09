package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.StaffAgenda;
import com.gestionesteticaintegral.bookings.dto.StaffAgenda.Slot;
import com.gestionesteticaintegral.bookings.dto.StaffAgenda.SlotType;
import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.domain.AgendaDefinition.RestrictionType;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.repository.ProfessionalBlockRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class StaffAgendaService {
    private final StaffBookingService staffBookings;
    private final BookingRepository bookings;
    private final AgendaService agenda;
    private final ProfessionalServiceRepository offerings;
    private final ProfessionalBlockRepository blocks;
    private final PaymentRepository payments;
    private final MercadoPagoOrderRepository onlineOrders;
    private final PaymentProofRepository proofs;
    private final Clock agendaClock;

    public StaffAgenda period(UUID userId, Role role, UUID professionalId, UUID serviceId, BookingStatus status,
            LocalDate from, LocalDate through, boolean history) {
        if (from.getYear() < 1 || through.getYear() > 9998 || from.isAfter(through)
                || java.time.temporal.ChronoUnit.DAYS.between(from, through) > 30) {
            throw new BusinessRuleException("INVALID_AGENDA_PERIOD", "Elegí un período ordenado de hasta 31 días");
        }
        UUID scope = staffBookings.scope(userId, role, professionalId);
        var now = LocalDateTime.now(agendaClock);
        var services = offerings.findAgendaServices(scope).stream()
                .map(service -> new StaffAgenda.ServiceFilter(service.getId(), service.getName())).toList();
        if (serviceId != null && services.stream().noneMatch(service -> service.id().equals(serviceId))) {
            throw new BusinessRuleException("INVALID_AGENDA_SERVICE", "Elegí un servicio del ámbito consultado");
        }
        var entries = bookings.findAgendaPeriod(scope, serviceId, from.atStartOfDay(),
                through.plusDays(1).atStartOfDay()).stream()
                .map(booking -> entry(booking, now, List.of()))
                .filter(entry -> status == null || entry.status() == status)
                .filter(entry -> history || entry.held()
                        || entry.status() == BookingStatus.CONFIRMED
                        || entry.status() == BookingStatus.PENDING_ATTENDANCE_CONFIRMATION
                        || entry.status() == BookingStatus.ATTENDED || entry.status() == BookingStatus.NO_SHOW)
                .toList();
        var nextHoldExpiry = bookings.findNextAgendaHoldExpiry(scope, from.minusDays(1).atStartOfDay(),
                through.plusDays(1).atStartOfDay(), now, BookingHoldExpirationService.EXPIRABLE)
                .map(expires -> expires.atZone(agendaClock.getZone()).toInstant()).orElse(null);
        if (history) {
            return new StaffAgenda(from, through, entries.reversed(), List.of(), List.of(), services, nextHoldExpiry);
        }

        var definition = agenda.get().definition();
        var slots = new ArrayList<Slot>();
        var professionalBlocks = blocks.findAgendaPeriod(scope, serviceId, from.atStartOfDay(),
                through.plusDays(1).atStartOfDay());
        var relevantOfferings = offerings.findAgendaOfferings(scope, serviceId);
        for (var date = from; !date.isAfter(through); date = date.plusDays(1)) {
            var dayStart = date.atStartOfDay();
            var dayEnd = date.plusDays(1).atStartOfDay();
            for (var block : professionalBlocks) {
                if (block.getStartsAt().isBefore(dayEnd) && block.getEndsAt().isAfter(dayStart)) {
                    slots.add(new Slot(SlotType.BLOCKED,
                            block.getStartsAt().isBefore(dayStart) ? dayStart : block.getStartsAt(),
                            block.getEndsAt().isAfter(dayEnd) ? dayEnd : block.getEndsAt(),
                            block.getProfessional().getName(), block.getReason()));
                }
            }
            for (var restriction : definition.restrictions()) {
                if (date.isBefore(restriction.startDate()) || date.isAfter(restriction.endDate())) continue;
                if (serviceId != null && restriction.serviceIds().contains(serviceId)
                        && restriction.type() == RestrictionType.ALLOW_SERVICES)
                    continue;
                slots.add(new Slot(SlotType.BLOCKED,
                        restriction.startTime() == null ? dayStart : date.atTime(restriction.startTime()),
                        restriction.endTime() == null ? dayEnd : date.atTime(restriction.endTime()), null,
                        restriction.type() == RestrictionType.BLOCK
                                ? "Bloqueo del centro" : "Horario restringido a ciertos servicios"));
            }
            for (var offering : relevantOfferings) {
                var treatment = offering.getTreatmentService();
                for (var start : agenda.startsForAgenda(definition, offering, date, now)) {
                    slots.add(new Slot(SlotType.AVAILABLE, start, start.plusMinutes(treatment.getDurationMinutes()),
                            offering.getProfessional().getName(), treatment.getName()));
                }
            }
        }
        var specialDays = definition.specialDays().stream().map(day -> day.date()).distinct()
                .filter(date -> !date.isBefore(from) && !date.isAfter(through)).toList();
        return new StaffAgenda(from, through, entries, slots.stream().distinct()
                .sorted(Comparator.comparing(Slot::startsAt)).toList(), specialDays, services, nextHoldExpiry);
    }

    public StaffAgenda.Detail detail(UUID userId, Role role, UUID bookingId) {
        UUID scope = staffBookings.scope(userId, role, null);
        var booking = bookings.findAgendaDetail(bookingId, scope)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        var now = LocalDateTime.now(agendaClock);
        var summaries = proofs.findBookingProofsByBookingIds(List.of(bookingId)).stream()
                .map(TransferProofSummary::from).toList();
        var entry = entry(booking, now, summaries);
        var payment = payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream().findFirst().orElse(null);
        if (booking.getPaymentMethod() == PaymentMethod.MERCADO_PAGO) {
            payment = onlineOrders.findFirstByBookingIdOrderByAttemptNumberDesc(bookingId)
                    .map(order -> order.getPayment()).orElse(payment);
        }
        boolean canResolve = entry.held() && (entry.status() == BookingStatus.PENDING_CASH_APPROVAL
                || role == Role.ADMIN && (entry.status() == BookingStatus.PENDING_ADMIN_APPROVAL
                    || entry.status() == BookingStatus.PENDING_TRANSFER_VALIDATION && entry.booking().proofId() != null));
        var holdExpiresAt = entry.held() ? booking.getHeldUntil().atZone(agendaClock.getZone()).toInstant() : null;
        return new StaffAgenda.Detail(entry, payment == null ? null : payment.getStatus(),
                booking.getPaymentMethod() == null, holdExpiresAt, CancellationPolicy.isCancellableByStaff(booking, now),
                BookingRescheduleService.isEligible(booking, now), canResolve);
    }

    private StaffAgenda.Entry entry(Booking booking, LocalDateTime now, List<TransferProofSummary> summaries) {
        var status = booking.getStatus();
        boolean held = BookingHoldExpirationService.EXPIRABLE.contains(status)
                && booking.getHeldUntil() != null && booking.getHeldUntil().isAfter(now);
        if (!held && BookingHoldExpirationService.EXPIRABLE.contains(status)) status = BookingStatus.EXPIRED;
        var pendingProof = summaries.stream().filter(proof -> proof.reviewStatus() == PaymentProofStatus.PENDING)
                .map(TransferProofSummary::proofId).reduce((older, newer) -> newer).orElse(null);
        return new StaffAgenda.Entry(StaffBookingPending.from(booking, pendingProof, summaries), status, held);
    }
}
