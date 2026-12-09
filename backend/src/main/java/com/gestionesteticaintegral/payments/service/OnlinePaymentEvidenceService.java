package com.gestionesteticaintegral.payments.service;

import java.time.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import com.gestionesteticaintegral.domain.OnlinePaymentVerification;
import com.gestionesteticaintegral.repository.OnlinePaymentVerificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service @RequiredArgsConstructor @Slf4j
public class OnlinePaymentEvidenceService {
    private final OnlinePaymentVerificationRepository verifications;
    private final PlatformTransactionManager transactionManager;
    private final Clock agendaClock;
    public void failure(String externalId, String result, String detail) {
        var tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            tx.executeWithoutResult(status -> verifications.save(new OnlinePaymentVerification(null,
                    externalId, result, null, null, null, null, detail, true, LocalDateTime.now(agendaClock))));
        } catch (RuntimeException exception) {
            // Si la base de datos no está disponible, conserva un registro alternativo del error sin información sensible.
            log.warn("No se pudo persistir evidencia CU45 ({})", result, exception);
        }
    }
}
