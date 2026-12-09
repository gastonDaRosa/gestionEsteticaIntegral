package com.gestionesteticaintegral.domain;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Immutable quantity of one treatment copied into an issued voucher. */
@Entity
@Table(name = "voucher_lines", uniqueConstraints = @UniqueConstraint(
        name = "uk_voucher_lines_voucher_service", columnNames = {"voucher_id", "service_id"}))
public class VoucherLine {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "voucher_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_voucher_lines_voucher"))
    private Voucher voucher;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_voucher_lines_service"))
    private TreatmentService treatmentService;

    @Positive
    @Column(name = "sessions_included", nullable = false, updatable = false)
    private int sessionsIncluded;

    protected VoucherLine() { }

    public VoucherLine(Voucher voucher, TreatmentService treatmentService, int sessionsIncluded) {
        this.voucher = Objects.requireNonNull(voucher, "Voucher is required");
        this.treatmentService = Objects.requireNonNull(treatmentService,
                "Treatment service is required");
        if (sessionsIncluded <= 0) throw new IllegalArgumentException("Session count must be positive");
        this.sessionsIncluded = sessionsIncluded;
    }

    public UUID getId() { return id; }
    public Voucher getVoucher() { return voucher; }
    public TreatmentService getTreatmentService() { return treatmentService; }
    public int getSessionsIncluded() { return sessionsIncluded; }
}
