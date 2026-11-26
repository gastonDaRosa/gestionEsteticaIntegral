package com.gestionesteticaintegral.payments.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.service.AgendaService;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentResolution;
import com.gestionesteticaintegral.domain.PaymentResolutionType;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.repository.PaymentResolutionRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingRefundService {
    private final PaymentRepository payments;
    private final BookingRepository bookings;
    private final PaymentResolutionRepository resolutions;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final AgendaService agenda;
    private final Clock agendaClock;

    public record Pending(UUID paymentId, UUID bookingId, String clientName, String serviceName,
            PaymentMethod method, BigDecimal amount, String professionalName, LocalDateTime startsAt,
            LocalDateTime endsAt, LocalDateTime cancelledAt, String cancelledBy, String cancellationReason) { }

    @Transactional(readOnly = true)
    public List<Pending> pending() {
        var pendingPayments = payments.findForCancellationRefunds(BookingStatus.CANCELLED_BY_BUSINESS,
                List.of(PaymentStatus.APPROVED, PaymentStatus.APPROVED_BUT_BLOCKED));
        if (pendingPayments.isEmpty()) return List.of();

        var bookingIds = pendingPayments.stream().map(Payment::getBooking).map(booking -> booking.getId()).distinct().toList();
        var actors = new HashMap<UUID, AuditLog>();
        for (var audit : auditLogs.findByEntityAndEntityIdInOrderByOccurredAtDescIdDesc("Booking:CANCEL_BY_BUSINESS", bookingIds)) {
            actors.putIfAbsent(audit.getEntityId(), audit);
        }

        return pendingPayments.stream().map(payment -> {
                    var booking = payment.getBooking();
                    var client = booking.getClient();
                    String clientName = client.getFirstName() + (client.getLastName() == null ? "" : " " + client.getLastName());
                    var offering = booking.getProfessionalService();
                    var audit = actors.get(booking.getId());
                    var actor = audit == null ? null : audit.getActorUser();
                    String actorName = actor == null ? null : actor.getDisplayName();
                    if (actor != null && (actorName == null || actorName.isBlank())) {
                        actorName = actor.getEmailAccess() == null ? actor.getId().toString() : actor.getEmailAccess();
                    }
                    return new Pending(payment.getId(), booking.getId(), clientName,
                            offering.getTreatmentService().getName(), payment.getMethod(), payment.getAmount(),
                            offering.getProfessional().getName(), booking.getStartsAt(), booking.getEndsAt(),
                            booking.getCancelledAt(), actorName, booking.getCancellationReason());
                }).toList();
    }

    @Transactional
    public void recordRefund(UUID userId, UUID bookingId, UUID paymentId, String reference) {
        agenda.lockForPaymentProcessing();
        var booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        var payment = payments.findById(paymentId)
                .filter(found -> found.getBooking() != null && found.getBooking().getId().equals(bookingId))
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado"));
        if (booking.getStatus() != BookingStatus.CANCELLED_BY_BUSINESS) {
            throw new ConflictException("BOOKING_NOT_CANCELLED_BY_BUSINESS", "La reserva no tiene cancelación administrativa");
        }
        if (payment.getStatus() == PaymentStatus.REFUNDED) return;
        if (!payment.isRefundable()) {
            throw new ConflictException("PAYMENT_NOT_REFUNDABLE", "El pago ya no tiene una devolución pendiente");
        }
        var actor = users.findById(userId).orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        resolutions.save(new PaymentResolution(payment, PaymentResolutionType.REFUND, payment.getAmount(),
                null, reference.strip(), LocalDateTime.now(agendaClock), actor));
        payment.markRefunded();
    }
}
