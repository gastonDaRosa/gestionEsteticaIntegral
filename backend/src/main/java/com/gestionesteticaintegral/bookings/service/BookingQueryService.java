package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.BookingQueryDetails;

import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingQueryService {
    private final BookingRepository bookings;
    private final PaymentRepository payments;

    @Transactional(readOnly = true)
    public List<BookingQueryDetails> mine(UUID userId) {
        var owned = bookings.findByOwner(userId);
        if (owned.isEmpty()) return List.of();
        Map<UUID, Payment> latest = payments.findByBookingIdIn(
                owned.stream().map(Booking::getId).toList()).stream()
                .sorted(Comparator.comparing(Payment::getCreatedAt).reversed())
                .collect(Collectors.toMap(payment -> payment.getBooking().getId(),
                        Function.identity(), (first, ignored) -> first));
        return owned.stream()
                .map(booking -> BookingQueryDetails.from(booking, latest.get(booking.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public BookingQueryDetails mineById(UUID userId, UUID bookingId) {
        var booking = bookings.findOwnedById(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada"));
        var payment = payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .findFirst().orElse(null);
        return BookingQueryDetails.from(booking, payment);
    }
}
