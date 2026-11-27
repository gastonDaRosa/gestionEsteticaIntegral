package com.gestionesteticaintegral.payments.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.*;
import com.gestionesteticaintegral.domain.PaymentContinuationStatus;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.payments.dto.*;
import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class PaymentProcessingQueryService {
    private final OnlinePaymentVerificationRepository verifications;
    private final OnlinePaymentContinuationRepository continuations;
    private final OnlinePaymentContinuationService worker;
    private final org.springframework.transaction.PlatformTransactionManager transactionManager;
    private Pageable page(int number) { return PageRequest.of(Math.max(0, number), 25, Sort.by("createdAt").descending().and(Sort.by("id"))); }
    @Transactional(readOnly = true)
    public List<PaymentVerificationResponse> verifications(int page, boolean reviewOnly) {
        return (reviewOnly ? verifications.findByReviewRequiredTrue(page(page)) : verifications.findAll(page(page)))
                .stream().map(PaymentVerificationResponse::from).toList();
    }
    @Transactional(readOnly = true)
    public List<PaymentContinuationResponse> continuations(int page) {
        return continuations.findForConfirmationReview(PaymentContinuationStatus.CONFIRMED, page(page))
                .stream().map(PaymentContinuationResponse::from).toList();
    }
    public PaymentContinuationResponse retry(java.util.UUID id) {
        var task = continuations.findById(id).orElseThrow(() ->
                new com.gestionesteticaintegral.shared.exception.ResourceNotFoundException("Continuacion no encontrada"));
        if (task.getStatus() != PaymentContinuationStatus.PENDING)
            throw new com.gestionesteticaintegral.shared.exception.ConflictException("CONTINUATION_NOT_PENDING",
                    "La continuacion ya fue resuelta o requiere coordinacion administrativa.");
        worker.process(id);
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        return tx.execute(status -> PaymentContinuationResponse.from(continuations.findById(id).orElseThrow()));
    }
}
