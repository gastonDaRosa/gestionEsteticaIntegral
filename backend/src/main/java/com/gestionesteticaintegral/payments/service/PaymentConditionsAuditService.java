package com.gestionesteticaintegral.payments.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.PaymentConditionsRevisionRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PaymentConditionsAuditService {
    private final PaymentConditionsRevisionRepository revisions;
    private final Clock agendaClock;
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(TreatmentService service) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        UUID actor = authentication != null && authentication.getPrincipal() instanceof UUID id ? id : null;
        revisions.saveAndFlush(new PaymentConditionsRevision(service, actor, LocalDateTime.now(agendaClock)));
    }
}
