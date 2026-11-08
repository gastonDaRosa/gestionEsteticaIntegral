package com.gestionesteticaintegral.repository;

import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.gestionesteticaintegral.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    boolean existsByBookingId(UUID bookingId);
    List<Payment> findByBookingIdIn(List<UUID> bookingIds);
    List<Payment> findByBookingIdOrderByCreatedAtDesc(UUID bookingId);
}
