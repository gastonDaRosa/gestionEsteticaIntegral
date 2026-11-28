package com.gestionesteticaintegral.payments.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Payment;
import com.gestionesteticaintegral.domain.PaymentPurpose;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.repository.PaymentRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffBookingPaymentService {
    private final PaymentRepository payments;

    @Transactional(propagation = Propagation.MANDATORY)
    public PaymentStatus recordCashReceipt(Booking booking, LocalDateTime receivedAt) {
        var amount = booking.getRequestedPaymentAmount();
        var purpose = amount.compareTo(booking.getAgreedPrice()) == 0 ? PaymentPurpose.FULL : PaymentPurpose.DEPOSIT;
        var payment = Payment.forBooking(booking, purpose, amount, receivedAt);
        payment.approve(receivedAt, null);
        return payments.save(payment).getStatus();
    }

    public PaymentStatus status(UUID bookingId) {
        return payments.findByBookingIdOrderByCreatedAtDesc(bookingId).stream()
                .findFirst().map(Payment::getStatus).orElse(null);
    }
}
