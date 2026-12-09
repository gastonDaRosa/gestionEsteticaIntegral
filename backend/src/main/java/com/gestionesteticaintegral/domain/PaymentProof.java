package com.gestionesteticaintegral.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Reference to a bank-transfer receipt retained for administrative review. */
@Entity
@Table(name = "payment_proofs")
public class PaymentProof {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_payment_proofs_payment"))
    private Payment payment;

    @NotBlank
    @Column(name = "file_reference", nullable = false, length = 500)
    private String fileReference;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private PaymentProofStatus reviewStatus;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    protected PaymentProof() { }

    public PaymentProof(Payment payment, String fileReference) {
        this.payment = Objects.requireNonNull(payment, "Payment is required");
        if (payment.getMethod() != PaymentMethod.BANK_TRANSFER)
            throw new IllegalArgumentException("A proof must belong to a bank transfer");
        if (fileReference == null || fileReference.isBlank()
                || fileReference.trim().length() > 500)
            throw new IllegalArgumentException("A valid file reference is required");
        this.fileReference = fileReference.trim();
        this.reviewStatus = PaymentProofStatus.PENDING;
    }

    public void accept(LocalDateTime reviewedAt) {
        review(reviewedAt, PaymentProofStatus.ACCEPTED);
    }

    public void reject(LocalDateTime reviewedAt) {
        review(reviewedAt, PaymentProofStatus.REJECTED);
    }

    private void review(LocalDateTime reviewedAt, PaymentProofStatus next) {
        if (reviewStatus != PaymentProofStatus.PENDING)
            throw new IllegalStateException("Proof has already been reviewed");
        this.reviewedAt = Objects.requireNonNull(reviewedAt, "Review time is required");
        this.reviewStatus = next;
    }

    public UUID getId() { return id; }
    public Payment getPayment() { return payment; }
    public String getFileReference() { return fileReference; }
    public PaymentProofStatus getReviewStatus() { return reviewStatus; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
}
