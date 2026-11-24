package com.gestionesteticaintegral.bookings.service;

import java.util.AbstractMap.SimpleEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.ConfirmationSource;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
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
        var pending = new ArrayList<Map.Entry<Booking, UUID>>();
        bookings.findPendingForProfessional(BookingStatus.PENDING_CASH_APPROVAL, scope)
                .forEach(booking -> pending.add(new SimpleEntry<>(booking, null)));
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
        // Solo los comprobantes de estas reservas: no se recorre el resto.
        var proofsByBooking = byBooking(proofs.findBookingProofsByBookingIds(
                pending.stream().map(entry -> entry.getKey().getId()).collect(Collectors.toSet())));
        return pending.stream()
                .map(entry -> StaffBookingPending.from(entry.getKey(), entry.getValue(),
                        proofsByBooking.getOrDefault(entry.getKey().getId(), List.of())))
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
        return history.stream().map(booking -> {
            var bookingProofs = proofsByBooking.getOrDefault(booking.getId(), List.of());
            UUID awaitingReview = bookingProofs.stream()
                    .filter(proof -> proof.reviewStatus() == PaymentProofStatus.PENDING)
                    .map(TransferProofSummary::proofId).reduce((older, newer) -> newer).orElse(null);
            return StaffBookingPending.from(booking, awaitingReview, bookingProofs);
        }).toList();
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
