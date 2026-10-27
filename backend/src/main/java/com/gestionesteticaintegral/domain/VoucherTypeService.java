package com.gestionesteticaintegral.domain;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Positive;

/** Number of sessions of one treatment included in a voucher template. */
@Entity
@Table(name = "voucher_type_services")
public class VoucherTypeService {
    @EmbeddedId
    private VoucherTypeServiceId id;

    @MapsId("voucherTypeId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "voucher_type_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_voucher_type_services_type"))
    private VoucherType voucherType;

    @MapsId("serviceId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_voucher_type_services_service"))
    private TreatmentService treatmentService;

    @Positive
    @Column(name = "sessions_included", nullable = false)
    private int sessionsIncluded;

    protected VoucherTypeService() { }

    public VoucherTypeService(VoucherType voucherType, TreatmentService treatmentService,
            int sessionsIncluded) {
        this.voucherType = Objects.requireNonNull(voucherType, "Voucher type is required");
        this.treatmentService = Objects.requireNonNull(treatmentService, "Treatment service is required");
        changeSessionsIncluded(sessionsIncluded);
        this.id = new VoucherTypeServiceId(voucherType.getId(), treatmentService.getId());
    }

    public void changeSessionsIncluded(int sessionsIncluded) {
        if (sessionsIncluded <= 0) throw new IllegalArgumentException("Session count must be positive");
        this.sessionsIncluded = sessionsIncluded;
    }

    public VoucherTypeServiceId getId() { return id; }
    public VoucherType getVoucherType() { return voucherType; }
    public TreatmentService getTreatmentService() { return treatmentService; }
    public int getSessionsIncluded() { return sessionsIncluded; }
}
