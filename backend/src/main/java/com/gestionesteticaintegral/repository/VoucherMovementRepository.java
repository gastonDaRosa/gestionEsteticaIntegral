package com.gestionesteticaintegral.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.VoucherMovement;

public interface VoucherMovementRepository extends JpaRepository<VoucherMovement, UUID> {
    List<VoucherMovement> findByBookingIdOrderById(UUID bookingId);
}
