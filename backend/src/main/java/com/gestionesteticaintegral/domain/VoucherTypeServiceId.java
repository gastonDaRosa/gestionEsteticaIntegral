package com.gestionesteticaintegral.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Composite key corresponding to the two key columns in the logical MER. */
@Embeddable
public class VoucherTypeServiceId implements Serializable {
    @Column(name = "voucher_type_id")
    private UUID voucherTypeId;

    @Column(name = "service_id")
    private UUID serviceId;

    protected VoucherTypeServiceId() { }

    public VoucherTypeServiceId(UUID voucherTypeId, UUID serviceId) {
        this.voucherTypeId = voucherTypeId;
        this.serviceId = serviceId;
    }

    public UUID getVoucherTypeId() { return voucherTypeId; }
    public UUID getServiceId() { return serviceId; }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof VoucherTypeServiceId that)) return false;
        return Objects.equals(voucherTypeId, that.voucherTypeId)
                && Objects.equals(serviceId, that.serviceId);
    }

    @Override public int hashCode() { return Objects.hash(voucherTypeId, serviceId); }
}
