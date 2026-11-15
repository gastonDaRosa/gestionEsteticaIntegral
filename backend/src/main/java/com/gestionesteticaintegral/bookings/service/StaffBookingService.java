package com.gestionesteticaintegral.bookings.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.ProfessionalRepository;
import com.gestionesteticaintegral.repository.UserRepository;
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

    @Transactional(readOnly = true)
    public List<StaffBookingPending> pending(UUID userId, Role role, UUID professionalId) {
        UUID scope = scope(userId, role, professionalId);
        var result = new ArrayList<StaffBookingPending>();
        bookings.findPendingForProfessional(BookingStatus.PENDING_CASH_APPROVAL, scope)
                .forEach(booking -> result.add(StaffBookingPending.from(booking, null)));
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
        return history.stream()
                .map(booking -> StaffBookingPending.from(booking, pendingProofs.get(booking.getId()))).toList();
    }

    @Transactional
    public void approveWithoutUpfrontPayment(UUID userId, UUID bookingId) {
        User actor = users.findById(userId).orElse(null);

        confirmations.confirm(bookingId, ConfirmationSource.APPROVED_NO_UPFRONT, actor);
    }

    @Transactional
    public void approveCash(UUID userId, Role role, UUID bookingId) {
        var booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        UUID owner = booking.getProfessionalService().getProfessional().getUser().getId();
        if (role != Role.ADMIN && (role != Role.COLLABORATOR || !owner.equals(userId))) {
            throw new ResourceNotFoundException("Reserva no encontrada");
        }

        User actor = users.findById(userId).orElse(null);

        confirmations.confirm(bookingId,ConfirmationSource.APPROVED_CASH, actor);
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
