package com.gestionesteticaintegral.domain;

import java.math.BigDecimal;
import java.util.Objects;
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

/**
 * A treatment offered by the business (Servicio in the logical ER model).
 */
@Entity
@Table(name = "services")
public class TreatmentService {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotBlank
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Positive
    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "current_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal currentPrice;

    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "current_deposit", nullable = false, precision = 12, scale = 2)
    private BigDecimal currentDeposit;

    protected TreatmentService() {
        // Required by JPA.
    }

    public TreatmentService(String name, int durationMinutes, BigDecimal currentPrice,
            BigDecimal currentDeposit) {
        updateDetails(name, durationMinutes, currentPrice, currentDeposit);
    }

    public void updateDetails(String name, int durationMinutes, BigDecimal currentPrice,
            BigDecimal currentDeposit) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Service name is required");
        }
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("Duration must be greater than zero");
        }
        requireNonNegative(currentPrice, "Current price");
        requireNonNegative(currentDeposit, "Current deposit");

        this.name = name.trim();
        this.durationMinutes = durationMinutes;
        this.currentPrice = currentPrice;
        this.currentDeposit = currentDeposit;
    }

    private static void requireNonNegative(BigDecimal amount, String fieldName) {
        Objects.requireNonNull(amount, fieldName + " is required");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException(fieldName + " cannot be negative");
        }
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public BigDecimal getCurrentPrice() {
        return currentPrice;
    }

    public BigDecimal getCurrentDeposit() {
        return currentDeposit;
    }
}
