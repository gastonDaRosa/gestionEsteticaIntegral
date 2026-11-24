package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.AbstractMap.SimpleEntry;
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
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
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
        var pending = new ArrayList<Map.Entry<Booking, UUID>>();
        var cash = bookings.findPendingForProfessional(BookingStatus.PENDING_CASH_APPROVAL, scope);
        cash.forEach(booking -> pending.add(new SimpleEntry<>(booking, null)));
        if (role == Role.ADMIN) {
            bookings.findPendingForProfessional(BookingStatus.PENDING_ADMIN_APPROVAL, scope)
                    .forEach(booking -> pending.add(new SimpleEntry<>(booking, null)));
            proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING).stream()
                    .filter(proof -> proof.getPayment().getBooking().getStatus()
                            == BookingStatus.PENDING_TRANSFER_VALIDATION)
                    .filter(proof -> scope == null || proof.getPayment().getBooking()
                            .getProfessionalService().getProfessional().getId().equals(scope))
                    .forEach(proof -> pending.add(new SimpleEntry<>(proof.getPayment().getBooking(), proof.getId())));
        }
        if (pending.isEmpty()) return List.of();
        var cashHistory = cashHistory(cash, scope);
        // Solo los comprobantes de estas reservas: no se recorre el resto.
        var proofsByBooking = byBooking(proofs.findBookingProofsByBookingIds(
                pending.stream().map(entry -> entry.getKey().getId()).collect(Collectors.toSet())));
        return pending.stream()
                .map(entry -> StaffBookingPending.from(entry.getKey(), entry.getValue(),
                        proofsByBooking.getOrDefault(entry.getKey().getId(), List.of()),
                        cashHistoryFor(entry.getKey(), cashHistory)))
                .sorted(Comparator.comparing(StaffBookingPending::startsAt)).toList();
    }

    /**
     * Historial del personal. Cada reserva trae todos sus comprobantes, aunque ya se hayan aceptado o
     * rechazado, para consultarlos después de la revisión. Los comprobantes se buscan con el mismo
     * alcance que las reservas: un colaborador solo recibe los de su profesional. Si la reserva sigue
     * esperando validación lo decide su estado, no la presencia de un comprobante.
     */
    @Transactional(readOnly = true)
    public List<StaffBookingPending> history(UUID userId, Role role, UUID professionalId) {
        UUID scope = scope(userId, role, professionalId);
        var history = scope == null ? bookings.findAllHistory() : bookings.findHistoryForProfessional(scope);
        if (history.isEmpty()) return List.of();
        var proofsByBooking = byBooking(proofs.findBookingProofsForProfessional(scope));
        var cashHistory = cashHistory(history, scope);
        return history.stream().map(booking -> {
            var bookingProofs = proofsByBooking.getOrDefault(booking.getId(), List.of());
            UUID awaitingReview = bookingProofs.stream()
                    .filter(proof -> proof.reviewStatus() == PaymentProofStatus.PENDING)
                    .map(TransferProofSummary::proofId).reduce((older, newer) -> newer).orElse(null);
            return StaffBookingPending.from(booking, awaitingReview, bookingProofs, cashHistoryFor(booking, cashHistory));
        }).toList();
    }

    /** El historial de efectivo solo acompaña a las solicitudes en efectivo que esperan decisión. */
    private static CashHistory cashHistoryFor(Booking booking, Map<UUID, CashHistory> cashHistory) {
        return booking.getStatus() == BookingStatus.PENDING_CASH_APPROVAL
                ? cashHistory.getOrDefault(booking.getClient().getId(), NO_HISTORY) : null;
    }

    private static Map<UUID, List<TransferProofSummary>> byBooking(List<PaymentProof> found) {
        return found.stream().collect(Collectors.groupingBy(proof -> proof.getPayment().getBooking().getId(),
                Collectors.mapping(TransferProofSummary::from, Collectors.toList())));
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
