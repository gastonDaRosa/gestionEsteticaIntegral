package com.gestionesteticaintegral.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.LatePaymentIncident;
import com.gestionesteticaintegral.domain.LatePaymentIncidentStatus;

public interface LatePaymentIncidentRepository extends JpaRepository<LatePaymentIncident, UUID> {
    boolean existsByPaymentId(UUID paymentId);

    List<LatePaymentIncident> findByStatusInOrderByCreatedAtDesc(
            List<LatePaymentIncidentStatus> statuses);
}
