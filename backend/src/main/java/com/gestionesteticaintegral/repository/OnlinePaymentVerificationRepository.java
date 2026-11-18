package com.gestionesteticaintegral.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.*;
import com.gestionesteticaintegral.domain.OnlinePaymentVerification;

public interface OnlinePaymentVerificationRepository extends JpaRepository<OnlinePaymentVerification, UUID> {
    Page<OnlinePaymentVerification> findByReviewRequiredTrue(Pageable page);
    Page<OnlinePaymentVerification> findByExternalOrderId(String externalOrderId, Pageable page);
}
