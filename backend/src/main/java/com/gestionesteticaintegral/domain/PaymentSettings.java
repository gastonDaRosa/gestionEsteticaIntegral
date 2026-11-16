package com.gestionesteticaintegral.domain;

import jakarta.persistence.*;

/** One payment policy for the whole business. Service policies only determine amounts. */
@Entity
@Table(name = "payment_settings")
public class PaymentSettings {
    @Id private String id = "MAIN";
    @Column(nullable = false) private boolean transferEnabled;
    @Column(nullable = false) private boolean cashEnabled;
    @Column(nullable = false) private boolean mercadoPagoEnabled;
    @Column(nullable = false) private int paymentHoldHours = 12;
    @Column(nullable = false) private int approvalHoldHours = 24;
    @Column(nullable = false) private long revision;
    @Version private long version;

    protected PaymentSettings() { }

    public void update(boolean transfer, boolean cash, boolean mercadoPago, int paymentHours, int approvalHours) {
        if (paymentHours <= 0 || approvalHours <= 0)
            throw new IllegalArgumentException("Los plazos deben ser horas enteras mayores que cero");
        transferEnabled = transfer;
        cashEnabled = cash;
        mercadoPagoEnabled = mercadoPago;
        paymentHoldHours = paymentHours;
        approvalHoldHours = approvalHours;
        revision++;
    }

    public String snapshot() {
        return ";transfer=" + transferEnabled + ";cash=" + cashEnabled + ";mercadoPago=" + mercadoPagoEnabled
                + ";paymentHoldHours=" + paymentHoldHours + ";approvalHoldHours=" + approvalHoldHours
                + ";settingsVersion=" + version;
    }
    public boolean isTransferEnabled() { return transferEnabled; }
    public boolean isCashEnabled() { return cashEnabled; }
    public boolean isMercadoPagoEnabled() { return mercadoPagoEnabled; }
    public int getPaymentHoldHours() { return paymentHoldHours; }
    public int getApprovalHoldHours() { return approvalHoldHours; }
    public long getVersion() { return version; }
}
