package com.gestionesteticaintegral.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.gestionesteticaintegral.domain.PaymentConditionsRevision;

public interface PaymentConditionsRevisionRepository extends JpaRepository<PaymentConditionsRevision, UUID> {
    List<PaymentConditionsRevision> findByServiceIdOrderByChangedAtDescIdDesc(UUID serviceId);
}
