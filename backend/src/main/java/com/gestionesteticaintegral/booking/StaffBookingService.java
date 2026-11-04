package com.gestionesteticaintegral.booking;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.ProfessionalRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffBookingService {
    private final BookingRepository bookings;
    private final ProfessionalRepository professionals;
    private final PaymentProofRepository proofs;
    private final Clock agendaClock;

    public record Pending(UUID bookingId, UUID professionalId, String professionalName,
            String clientName, String serviceName, LocalDateTime startsAt,
            LocalDateTime endsAt, LocalDateTime heldUntil, BookingStatus status,
            PaymentMethod paymentMethod, UUID proofId) {
        static Pending from(Booking booking, UUID proofId) {
            var professional = booking.getProfessionalService().getProfessional();
            var client = booking.getClient();
            return new Pending(booking.getId(), professional.getId(), professional.getName(),
                    client.getFirstName() + " " + (client.getLastName() == null ? "" : client.getLastName()),
                    booking.getProfessionalService().getTreatmentService().getName(),
                    booking.getStartsAt(), booking.getEndsAt(), booking.getHeldUntil(), booking.getStatus(),
                    booking.getPaymentMethod(), proofId);
        }
    }

    @Transactional(readOnly = true)
    public List<Pending> pending(UUID userId, Role role, UUID professionalId) {
        UUID scope = scope(userId, role, professionalId);
        var result = new ArrayList<Pending>();
        bookings.findPendingForProfessional(BookingStatus.PENDING_CASH_APPROVAL, scope)
                .forEach(booking -> result.add(Pending.from(booking, null)));
        if (role == Role.ADMIN) {
            proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING).stream()
                    .filter(proof -> proof.getPayment().getBooking().getStatus()
                            == BookingStatus.PENDING_TRANSFER_VALIDATION)
                    .filter(proof -> scope == null || proof.getPayment().getBooking()
                            .getProfessionalService().getProfessional().getId().equals(scope))
                    .forEach(proof -> result.add(Pending.from(proof.getPayment().getBooking(), proof.getId())));
        }
        return result.stream().sorted(Comparator.comparing(Pending::startsAt)).toList();
    }

    @Transactional(readOnly = true)
    public List<Pending> history(UUID userId, Role role, UUID professionalId) {
        UUID scope = scope(userId, role, professionalId);
        Map<UUID, UUID> pendingProofs = role == Role.ADMIN
                ? proofs.findBookingProofsByStatus(PaymentProofStatus.PENDING).stream()
                        .filter(proof -> proof.getPayment().getBooking() != null)
                        .collect(Collectors.toMap(proof -> proof.getPayment().getBooking().getId(),
                                proof -> proof.getId(), (first, ignored) -> first))
                : Map.of();
        var history = scope == null ? bookings.findAllHistory() : bookings.findHistoryForProfessional(scope);
        return history.stream()
                .map(booking -> Pending.from(booking, pendingProofs.get(booking.getId()))).toList();
    }

    @Transactional
    public void approveCash(UUID userId, Role role, UUID bookingId) {
        var booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        UUID owner = booking.getProfessionalService().getProfessional().getUser().getId();
        if (role != Role.ADMIN && (role != Role.COLLABORATOR || !owner.equals(userId))) {
            throw new ResourceNotFoundException("Reserva no encontrada");
        }
        if (booking.getStatus() != BookingStatus.PENDING_CASH_APPROVAL) {
            throw new BusinessRuleException("CASH_BOOKING_NOT_PENDING", "El turno ya no está pendiente de aprobación");
        }
        if (booking.getHeldUntil() == null || !LocalDateTime.now(agendaClock).isBefore(booking.getHeldUntil())) {
            throw new BusinessRuleException("CASH_HOLD_EXPIRED", "El plazo del turno venció. Revisá la disponibilidad antes de resolverlo");
        }
        booking.confirm();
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
