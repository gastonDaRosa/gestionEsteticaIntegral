package com.gestionesteticaintegral.bookings.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.StaffBookingCancellation.PaymentDetail;
import com.gestionesteticaintegral.bookings.dto.StaffBookingCancellation.Preview;
import com.gestionesteticaintegral.bookings.dto.StaffBookingCancellation.Request;
import com.gestionesteticaintegral.bookings.dto.StaffBookingCancellation.Result;
import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.notifications.service.BookingCancellationNoticeService;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
import com.gestionesteticaintegral.payments.service.MercadoPagoCancellationRequests;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;
import com.gestionesteticaintegral.vouchers.service.VoucherBookingCancellationService;
import com.gestionesteticaintegral.vouchers.service.VoucherBookingCancellationService.Reservation;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffBookingCancellationService {
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final PaymentProofRepository proofs;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final AgendaService agenda;
    private final BookingCancellationNoticeService notices;
    private final VoucherBookingCancellationService vouchers;
    private final Clock agendaClock;
    private final MercadoPagoCancellationRequests mercadoPagoCancellations;

    @Transactional(readOnly = true)
    public Preview preview(UUID userId, Role role, UUID bookingId) {
        var booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        requirePermission(booking, userId, role);
        return review(booking, vouchers.reservations(bookingId), LocalDateTime.now(agendaClock));
    }

    @Transactional
    public Result cancel(UUID userId, Role role, UUID bookingId, Request request) {
        // Se mantiene el orden de bloqueo de la cancelación web y la acreditación.
        agenda.lockForPaymentProcessing();
        var booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        requirePermission(booking, userId, role);
        var now = LocalDateTime.now(agendaClock);
        var reservations = vouchers.reservations(bookingId);
        var current = review(booking, reservations, now);
        if (!current.cancellable() || !current.reviewToken().equals(request.reviewToken())) {
            return new Result(current, false, false);
        }

        var actor = users.findById(userId).orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        booking.cancelByBusiness(now, request.reason().strip());
        mercadoPagoCancellations.requestFor(bookingId, now);
        vouchers.apply(booking, reservations, request.voucherEffect(), now);
        auditLogs.save(new AuditLog(actor, "Booking:CANCEL_BY_BUSINESS", bookingId,
                current.booking().status() + "; horario=" + current.booking().startsAt() + "/"
                        + current.booking().endsAt() + "; retención=" + current.booking().heldUntil()
                        + "; pagos=" + current.payments() + "; sesiones reservadas=" + current.reservedSessions(),
                booking.getStatus() + "; motivo=" + booking.getCancellationReason()
                        + "; devolución pendiente=" + current.refundAmount()
                        + "; tratamiento de sesiones=" + (reservations.isEmpty() ? null : request.voucherEffect()),
                agendaClock.instant()));
        boolean noticeQueued = notices.recordAdministrativeCancellation(booking);
        return new Result(review(booking, List.of(), now), true, noticeQueued);
    }

    private Preview review(Booking booking, List<Reservation> reservations, LocalDateTime now) {
        var bookingPayments = payments.findByBookingIdOrderByCreatedAtDesc(booking.getId()).stream()
                .sorted(Comparator.comparing(Payment::getId)).toList();
        var paymentDetails = bookingPayments.stream()
                .map(payment -> new PaymentDetail(payment.getId(), payment.getMethod(), payment.getStatus(), payment.getAmount()))
                .toList();
        var refund = bookingPayments.stream().filter(Payment::isRefundable)
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        var summaries = proofs.findBookingProofsByBookingIds(List.of(booking.getId())).stream()
                .map(TransferProofSummary::from).toList();
        var item = StaffBookingPending.from(booking, null, summaries);
        boolean cancellable = CancellationPolicy.isCancellableByStaff(booking, now);
        var sessionSnapshot = reservations.stream().map(entry -> entry.line().getId() + ":" + entry.quantity())
                .sorted().toList();
        return new Preview(item, cancellable,
                cancellable ? null : "La reserva ya no se puede cancelar. Revisá su estado y horario vigentes.",
                paymentDetails, refund, reservations.stream().mapToInt(Reservation::quantity).sum(),
                fingerprint(item + "|" + paymentDetails + "|" + sessionSnapshot));
    }

    private static String fingerprint(String snapshot) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(snapshot.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void requirePermission(Booking booking, UUID userId, Role role) {
        if (role != Role.ADMIN && (role != Role.COLLABORATOR
                || !booking.getProfessionalService().getProfessional().getUser().getId().equals(userId))) {
            throw new AccessDeniedException("No tenés permiso para cancelar esta reserva");
        }
    }
}
