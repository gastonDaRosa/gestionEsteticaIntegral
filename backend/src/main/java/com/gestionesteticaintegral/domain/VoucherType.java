package com.gestionesteticaintegral.domain;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/** Catalog template; its service lines define the total number of sessions. */
@Entity
@Table(name = "voucher_types")
public class VoucherType {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotBlank
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Positive
    @Column(name = "validity_months", nullable = false)
    private int validityMonths;

    protected VoucherType() { }

    public VoucherType(String name, BigDecimal price, int validityMonths) {
        update(name, price, validityMonths);
    }

    public void update(String name, BigDecimal price, int validityMonths) {
        if (name == null || name.isBlank() || name.trim().length() > 150)
            throw new IllegalArgumentException("Voucher type name is required and must fit in 150 characters");
        if (price == null || price.signum() < 0)
            throw new IllegalArgumentException("Voucher type price cannot be negative");
        if (validityMonths <= 0)
            throw new IllegalArgumentException("Validity must be a positive number of months");
        this.name = name.trim();
        this.price = price;
        this.validityMonths = validityMonths;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public int getValidityMonths() { return validityMonths; }
}
