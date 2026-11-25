package com.gestionesteticaintegral.bookings.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.BookingQueryDetails;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.payments.dto.TransferProofSummary;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;
import com.gestionesteticaintegral.repository.OnlinePaymentContinuationRepository;
import com.gestionesteticaintegral.repository.PaymentProofRepository;
import com.gestionesteticaintegral.repository.PaymentRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class BookingQueryService {
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final MercadoPagoOrderRepository onlineOrders;
    private final OnlinePaymentContinuationRepository continuations;
    private final PaymentProofRepository proofs;

    @Transactional(readOnly = true)
    public List<BookingQueryDetails> mine(UUID userId) {
        var owned = bookings.findByOwner(userId);
        if (owned.isEmpty()) return List.of();
        Map<UUID, Payment> latest = payments.findByBookingIdIn(
                owned.stream().map(Booking::getId).toList()).stream()
                .sorted(Comparator.comparing(Payment::getCreatedAt).reversed())
                .collect(Collectors.toMap(payment -> payment.getBooking().getId(),
                        Function.identity(), (first, ignored) -> first));
        // Los números de intento son crecientes incluso si dos reintentos tienen el mismo timestamp.
        var latestOnline = onlineOrders.findAllByBookingIdInOrderByAttemptNumberDesc(
                owned.stream().map(Booking::getId).toList()).stream().collect(Collectors.toMap(
                    order -> order.getBooking().getId(), order -> order.getPayment(), (first, ignored) -> first));
        latest.putAll(latestOnline);
        var continuationStates = continuations.findByOrderBookingIdIn(owned.stream().map(Booking::getId).toList())
                .stream().collect(Collectors.toMap(work -> work.getOrder().getBooking().getId(), work -> work.getStatus()));
        return owned.stream()
                .map(booking -> BookingQueryDetails.from(booking, latest.get(booking.getId()), continuationStates.get(booking.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public BookingQueryDetails mineById(UUID userId, UUID bookingId) {
        var booking = bookings.findOwnedById(bookingId, userId)
                .orElseThrow(() -> {
                    log.warn("Booking {} not found for user {}", bookingId, userId);
                    return new ResourceNotFoundException("Reserva no encontrada");
                });
        var payment = payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .findFirst().orElse(null);
        if (booking.getPaymentMethod() == PaymentMethod.MERCADO_PAGO)
            payment = onlineOrders.findFirstByBookingIdOrderByAttemptNumberDesc(bookingId)
                    .map(order -> order.getPayment()).orElse(payment);
        // Comprobantes en cualquier estado: la clienta los sigue viendo después de la revisión, sin poder cambiarlos.
        var bookingProofs = proofs.findBookingProofsByBookingIds(List.of(bookingId)).stream()
                .map(TransferProofSummary::from).toList();
        return BookingQueryDetails.from(booking, payment, continuations.findByOrderBookingId(bookingId)
                .map(work -> work.getStatus()).orElse(null), bookingProofs);
    }
}
