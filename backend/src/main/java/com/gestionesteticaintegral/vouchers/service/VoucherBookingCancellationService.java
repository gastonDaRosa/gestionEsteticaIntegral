package com.gestionesteticaintegral.vouchers.service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingCancellationPolicy;
import com.gestionesteticaintegral.domain.BookingCancellationPolicy.Initiator;
import com.gestionesteticaintegral.domain.BookingCancellationPolicy.VoucherSessionEffect;
import com.gestionesteticaintegral.domain.VoucherLine;
import com.gestionesteticaintegral.domain.VoucherMovement;
import com.gestionesteticaintegral.domain.VoucherMovementType;
import com.gestionesteticaintegral.repository.VoucherMovementRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VoucherBookingCancellationService {
    private final VoucherMovementRepository movements;

    public record Reservation(VoucherLine line, int quantity) { }

    public List<Reservation> reservations(UUID bookingId) {
        var balances = new LinkedHashMap<UUID, Reservation>();
        for (var movement : movements.findByBookingIdOrderById(bookingId)) {
            int delta = switch (movement.getType()) {
                case RESERVE -> movement.getQuantity();
                case USE, RELEASE -> -movement.getQuantity();
                default -> 0;
            };
            var line = movement.getVoucherLine();
            balances.merge(line.getId(), new Reservation(line, delta),
                    (previous, next) -> new Reservation(line, previous.quantity() + next.quantity()));
        }
        return balances.values().stream().filter(entry -> entry.quantity() > 0).toList();
    }

    public void apply(Booking booking, List<Reservation> reservations, VoucherSessionEffect choice, LocalDateTime now) {
        if (reservations.isEmpty()) return;
        if (choice == null) {
            throw new BusinessRuleException("VOUCHER_EFFECT_REQUIRED", "Elegí qué hacer con las sesiones reservadas");
        }
        var effect = BookingCancellationPolicy.decideVoucherSessionEffect(
                booking, Initiator.ADMINISTRATIVE, now, false, choice);
        var type = effect == VoucherSessionEffect.RELEASE ? VoucherMovementType.RELEASE : VoucherMovementType.USE;
        for (var reservation : reservations) {
            movements.save(new VoucherMovement(reservation.line(), booking, type, reservation.quantity(), now));
        }
    }
}
