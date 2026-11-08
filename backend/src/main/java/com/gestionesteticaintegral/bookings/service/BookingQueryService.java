package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.BookingQueryDetails;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingQueryService {
    private final BookingRepository bookings;

    @Transactional(readOnly = true)
    public List<BookingQueryDetails> mine(UUID userId) {
        return bookings.findByOwner(userId).stream().map(BookingQueryDetails::from).toList();
    }

    @Transactional(readOnly = true)
    public BookingQueryDetails mineById(UUID userId, UUID bookingId) {
        return BookingQueryDetails.from(bookings.findOwnedById(bookingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Reserva no encontrada")));
    }
}
