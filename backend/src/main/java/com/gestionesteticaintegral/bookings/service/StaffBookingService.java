package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.bookings.dto.StaffBookingPending.CashHistory;
import com.gestionesteticaintegral.bookings.event.CashBookingDecidedEvent;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.ProfessionalRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffBookingService {
    private final BookingRepository bookings;
    private final ProfessionalRepository professionals;
    private final PaymentProofRepository proofs;
    private final BookingConfirmationService confirmations;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final ApplicationEventPublisher events;
    private final Clock agendaClock;

    private static final CashHistory NO_HISTORY = new CashHistory(0, 0);
    private static final List<BookingStatus> PENDING_STATUSES = List.of(BookingStatus.PENDING_CASH_APPROVAL,
            BookingStatus.PENDING_ADMIN_APPROVAL, BookingStatus.PENDING_PAYMENT, BookingStatus.PENDING_TRANSFER_VALIDATION);

    @Transactional(readOnly = true)
    public List<StaffBookingPending> pending(UUID userId, Role role, UUID professionalId) {
        UUID scope = scope(userId, role, professionalId);
        var result = new ArrayList<StaffBookingPending>();
        var cash = bookings.findPendingForProfessional(BookingStatus.PENDING_CASH_APPROVAL, scope);
        var cashHistory = cashHistory(cash, scope);
        cash.forEach(booking -> result.add(StaffBookingPending.from(booking, null,
                cashHistory.getOrDefault(booking.getClient().getId(), NO_HISTORY))));
        if (role == Role.ADMIN) {
            bookings.findPendingForProfessional(BookingStatus.PENDING_ADMIN_APPROVAL, scope)
                    .forEach(booking -> result.add(StaffBookingPending.from(booking, null)));
            proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING).stream()
                    .filter(proof -> proof.getPayment().getBooking().getStatus()
                            == BookingStatus.PENDING_TRANSFER_VALIDATION)
                    .filter(proof -> scope == null || proof.getPayment().getBooking()
                            .getProfessionalService().getProfessional().getId().equals(scope))
                    .forEach(proof -> result.add(StaffBookingPending.from(proof.getPayment().getBooking(), proof.getId())));
        }
        return result.stream().sorted(Comparator.comparing(StaffBookingPending::startsAt)).toList();
    }

    @Transactional(readOnly = true)
    public List<StaffBookingPending> history(UUID userId, Role role, UUID professionalId) {
        UUID scope = scope(userId, role, professionalId);
        Map<UUID, UUID> pendingProofs = role == Role.ADMIN
                ? proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING).stream()
                        .filter(proof -> proof.getPayment().getBooking() != null)
                        .collect(Collectors.toMap(proof -> proof.getPayment().getBooking().getId(),
                                proof -> proof.getId(), (first, ignored) -> first))
                : Map.of();
        var history = scope == null ? bookings.findAllHistory() : bookings.findHistoryForProfessional(scope);
        var cashHistory = cashHistory(history, scope);
        return history.stream().map(booking -> StaffBookingPending.from(booking, pendingProofs.get(booking.getId()),
                booking.getStatus() == BookingStatus.PENDING_CASH_APPROVAL
                        ? cashHistory.getOrDefault(booking.getClient().getId(), NO_HISTORY) : null)).toList();
    }

    @Transactional
    public void approveWithoutUpfrontPayment(UUID userId, UUID bookingId) {
        User actor = users.findById(userId).orElse(null);

        confirmations.confirm(bookingId, ConfirmationSource.APPROVED_NO_UPFRONT, actor);
    }

    @Transactional
    public void approveCash(UUID userId, Role role, UUID bookingId) {
        var booking = lockCashBooking(userId, role, bookingId);
        if (booking.getStatus() == BookingStatus.CONFIRMED) return;
        requirePendingCash(booking);

        User actor = users.findById(userId).orElse(null);
        confirmations.confirm(bookingId, ConfirmationSource.APPROVED_CASH, actor);
        events.publishEvent(new CashBookingDecidedEvent(bookingId, true));
    }

    @Transactional
    public void rejectCash(UUID userId, Role role, UUID bookingId, String reason) {
        var booking = lockCashBooking(userId, role, bookingId);
        requirePendingCash(booking);
        var actor = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario responsable no encontrado"));
        String normalized = reason == null ? "" : reason.strip();
        if (normalized.length() > 500) {
            throw new BusinessRuleException("CASH_REJECTION_REASON_TOO_LONG", "El motivo admite hasta 500 caracteres");
        }
        booking.rejectCash();
        auditLogs.save(new AuditLog(actor, "Booking:REJECT_CASH", bookingId,
                BookingStatus.PENDING_CASH_APPROVAL.name(),
                normalized.isEmpty() ? BookingStatus.CASH_REJECTED.name() : "CASH_REJECTED: " + normalized,
                agendaClock.instant()));
        events.publishEvent(new CashBookingDecidedEvent(bookingId, false));
    }

    private Booking lockCashBooking(UUID userId, Role role, UUID bookingId) {
        var booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        UUID owner = booking.getProfessionalService().getProfessional().getUser().getId();
        if (role != Role.ADMIN && (role != Role.COLLABORATOR || !owner.equals(userId))) {
            throw new ResourceNotFoundException("Reserva no encontrada");
        }

        if (booking.getPaymentMethod() != PaymentMethod.CASH) {
            throw new BusinessRuleException("BOOKING_NOT_CASH", "La solicitud no corresponde a efectivo al asistir");
        }
        return booking;
    }

    private void requirePendingCash(Booking booking) {
        if (booking.getStatus() == BookingStatus.EXPIRED
                || (booking.getStatus() == BookingStatus.PENDING_CASH_APPROVAL && (booking.getHeldUntil() == null
                || !LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil())))) {
            throw new BusinessRuleException("BOOKING_HOLD_EXPIRED", "El plazo de esta solicitud venció");
        }
        if (booking.getStatus() == BookingStatus.CASH_REJECTED) {
            throw new ConflictException("CASH_ALREADY_REJECTED", "La solicitud ya fue rechazada");
        }
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new ConflictException("CASH_ALREADY_APPROVED", "La solicitud ya fue aprobada");
        }
        if (booking.getStatus() != BookingStatus.PENDING_CASH_APPROVAL) {
            throw new ConflictException("CASH_NOT_PENDING", "La solicitud ya no está pendiente");
        }
    }

    private Map<UUID, CashHistory> cashHistory(List<Booking> items, UUID professionalId) {
        var clientIds = items.stream().filter(booking -> booking.getStatus() == BookingStatus.PENDING_CASH_APPROVAL)
                .map(booking -> booking.getClient().getId()).distinct().toList();
        if (clientIds.isEmpty()) return Map.of();
        var result = new HashMap<UUID, CashHistory>();
        for (var count : bookings.countClientHistory(clientIds, LocalDateTime.now(agendaClock),
                PENDING_STATUSES, professionalId)) {
            var record = result.getOrDefault(count.getClientId(), NO_HISTORY);
            result.put(count.getClientId(), new CashHistory(record.previousBookings() + count.getTotal(),
                    record.noShows() + (count.getStatus() == BookingStatus.NO_SHOW ? count.getTotal() : 0)));
        }
        return result;
    }

    private UUID scope(UUID userId, Role role, UUID requestedProfessionalId) {
        if (role == Role.ADMIN) {
            if (requestedProfessionalId != null && !professionals.existsById(requestedProfessionalId)) {
                throw new ResourceNotFoundException("Profesional no encontrado");
            }
            return requestedProfessionalId;
        }
        if (role != Role.COLLABORATOR) {
            throw new ResourceNotFoundException("Profesional no encontrado");
        }
        var ownId = professionals.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Ficha profesional no encontrada")).getId();
        if (requestedProfessionalId != null && !ownId.equals(requestedProfessionalId)) {
            throw new ResourceNotFoundException("Profesional no encontrado");
        }
        return ownId;
    }
}
