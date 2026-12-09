package com.gestionesteticaintegral.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import jakarta.persistence.*;

/** Commercial policy owned by a service; amounts are always resolved on the server. */
@Embeddable
public class PaymentConditions {
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 20)
    private PaymentMode mode;
    @Enumerated(EnumType.STRING)
    @Column(name = "deposit_type", length = 20)
    private DepositType depositType;
    @Column(name = "deposit_value", precision = 12, scale = 2)
    private BigDecimal depositValue;
    // Legacy flags retained for historical policies. New reservations use PaymentSettings.
    @Column(name = "transfer_enabled", nullable = false)
    private boolean transferEnabled;
    @Column(name = "cash_enabled", nullable = false)
    private boolean cashEnabled;
    @Column(name = "mercado_pago_enabled", nullable = false)
    private boolean mercadoPagoEnabled;

    protected PaymentConditions() { }

    public PaymentConditions(PaymentMode mode, DepositType type, BigDecimal value,
            boolean transferEnabled, boolean cashEnabled, boolean mercadoPagoEnabled, BigDecimal price) {
        this.mode = Objects.requireNonNull(mode, "La modalidad es obligatoria");
        if (mode == PaymentMode.FULL_PAYMENT && (type != null || value != null))
            throw new IllegalArgumentException("El pago total no admite valores de seña");
        if (mode == PaymentMode.DEPOSIT) {
            Objects.requireNonNull(type, "El tipo de seña es obligatorio");
            Objects.requireNonNull(value, "El valor de seña es obligatorio");
            if (value.signum() < 0 || value.scale() > 2
                    || value.compareTo(new BigDecimal("9999999999.99")) > 0)
                throw new IllegalArgumentException("La seña admite valores no negativos con hasta dos decimales");
            if (type == DepositType.PERCENTAGE && (value.signum() <= 0 || value.compareTo(new BigDecimal("100")) > 0))
                throw new IllegalArgumentException("El porcentaje debe ser mayor que cero y hasta 100");
        }
        this.depositType = type;
        this.depositValue = value;
        this.transferEnabled = transferEnabled;
        this.cashEnabled = cashEnabled;
        this.mercadoPagoEnabled = mercadoPagoEnabled;
        requiredAmount(price);
    }

    public static PaymentConditions initial(BigDecimal deposit, BigDecimal price) {
        return new PaymentConditions(PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT, deposit,
                true, true, false, price);
    }

    public BigDecimal requiredAmount(BigDecimal price) {
        Objects.requireNonNull(price, "El precio es obligatorio");
        var amount = mode == PaymentMode.FULL_PAYMENT ? price
                : depositType == DepositType.PERCENTAGE
                ? price.multiply(depositValue).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                : depositValue;
        if (price.signum() < 0 || amount.compareTo(price) > 0)
            throw new IllegalArgumentException("La seña no puede superar el precio");
        if (mode == PaymentMode.DEPOSIT && depositType == DepositType.PERCENTAGE
                && price.signum() > 0 && amount.signum() == 0)
            throw new IllegalArgumentException("El porcentaje produce una seña menor a un centésimo");
        return amount;
    }

    public boolean allows(PaymentMethod method, BigDecimal amount) {
        return switch (method) {
            case BANK_TRANSFER -> transferEnabled && amount.signum() > 0;
            case CASH -> cashEnabled && amount.signum() > 0;
            case NO_UPFRONT -> amount.signum() == 0;
            case MERCADO_PAGO -> mercadoPagoEnabled && amount.signum() > 0;
        };
    }

    public String snapshot(BigDecimal price) {
        return "mode=" + mode + ";type=" + depositType + ";value=" + depositValue
                + ";price=" + price + ";minimum=" + requiredAmount(price)
                + ";transfer=" + transferEnabled + ";cash=" + cashEnabled
                + ";mercadoPago=" + mercadoPagoEnabled
                + ";paymentHoldHours=12;approvalHoldHours=24";
    }
    public String snapshot(BigDecimal price, PaymentSettings settings) {
        return "mode=" + mode + ";type=" + depositType + ";value=" + depositValue
                + ";price=" + price + ";minimum=" + requiredAmount(price) + settings.snapshot();
    }
    public PaymentMode getMode() { return mode; }
    public DepositType getDepositType() { return depositType; }
    public BigDecimal getDepositValue() { return depositValue; }
    public boolean isTransferEnabled() { return transferEnabled; }
    public boolean isCashEnabled() { return cashEnabled; }
    public boolean isMercadoPagoEnabled() { return mercadoPagoEnabled; }
}
