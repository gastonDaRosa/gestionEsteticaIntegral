package com.gestionesteticaintegral.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.gestionesteticaintegral.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    boolean existsByBookingId(UUID bookingId);
}
