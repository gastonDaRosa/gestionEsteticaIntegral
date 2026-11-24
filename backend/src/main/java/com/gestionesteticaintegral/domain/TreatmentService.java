package com.gestionesteticaintegral.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.ColumnDefault;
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

    @jakarta.persistence.Version
    @Column(nullable = false)
    private long version;

    @jakarta.persistence.Embedded
    private PaymentConditions paymentConditions;

    @Column(name = "payment_conditions_configured", nullable = false)
    private boolean paymentConditionsConfigured;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @Enumerated(EnumType.STRING)
    @ColumnDefault("'DRAFT'")
    @Column(name = "status", nullable = false, length = 20)
    private ServiceStatus status = ServiceStatus.DRAFT;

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

    @Column(length = 4000)
    private String description;

    @Column(length = 4000)
    private String conditions;

    @ColumnDefault("0")
    @Column(nullable = false)
    private int waitingMinutes;

    /** Servicio de Jornada Especial: solo se reserva dentro de una jornada, en bloques de su duración. */
    @ColumnDefault("false")
    @Column(name = "special_day", nullable = false)
    private boolean specialDay;

    public boolean isSpecialDay() { return specialDay; }
    public void setSpecialDay(boolean specialDay) { this.specialDay = specialDay; }

    public void updatePublicDetails(String description, String conditions, Integer waitingMinutes) {
        if ((description != null && description.length() > 4000)
                || (conditions != null && conditions.length() > 4000)
                || (waitingMinutes != null && (waitingMinutes < 0 || waitingMinutes > 1440)))
            throw new IllegalArgumentException("Información pública del servicio inválida");
        this.description = description == null ? null : description.trim();
        this.conditions = conditions == null ? null : conditions.trim();
        this.waitingMinutes = waitingMinutes == null ? 0 : waitingMinutes;
    }

    public String getDescription() { return description; }
    public String getConditions() { return conditions; }
    public int getWaitingMinutes() { return waitingMinutes; }

    protected TreatmentService() {
        // Required by JPA.
    }

    public TreatmentService(String name, int durationMinutes, BigDecimal currentPrice,
            BigDecimal currentDeposit) {
        updateDetails(name, durationMinutes, currentPrice, currentDeposit);
    }

    public void updateDetails(String name, int durationMinutes, BigDecimal currentPrice,
            BigDecimal currentDeposit) {
        if (name == null || name.isBlank() || name.trim().length() > 150) {
            throw new IllegalArgumentException("Service name is required");
        }
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("Duration must be greater than zero");
        }
        requireNonNegative(currentPrice, "Current price");
        requireNonNegative(currentDeposit, "Current deposit");
        if (currentDeposit.compareTo(currentPrice) > 0) {
            throw new IllegalArgumentException("La seña no puede superar el precio");
        }

        if (paymentConditionsConfigured
                && (this.currentPrice.compareTo(currentPrice) != 0
                    || this.currentDeposit.compareTo(currentDeposit) != 0)) {
            paymentConditions = new PaymentConditions(PaymentMode.DEPOSIT, DepositType.FIXED_AMOUNT,
                    currentDeposit, paymentConditions.isTransferEnabled(), paymentConditions.isCashEnabled(),
                    paymentConditions.isMercadoPagoEnabled(), currentPrice);
        }
        this.name = name.trim();
        this.durationMinutes = durationMinutes;
        this.currentPrice = currentPrice;
        this.currentDeposit = currentDeposit;
        if (!paymentConditionsConfigured) paymentConditions = PaymentConditions.initial(currentDeposit, currentPrice);
    }

    public void configurePaymentConditions(PaymentConditions conditions) {
        this.currentDeposit = conditions.requiredAmount(currentPrice);
        this.paymentConditions = conditions;
        this.paymentConditionsConfigured = true;
    }

    public PaymentConditions getPaymentConditions() { return paymentConditions; }
    public boolean isPaymentConditionsConfigured() { return paymentConditionsConfigured; }
    public long getVersion() { return version; }

    private static void requireNonNegative(BigDecimal amount, String fieldName) {
        Objects.requireNonNull(amount, fieldName + " is required");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException(fieldName + " cannot be negative");
        }
        // Mantiene la precisión decimal del MER incluso fuera de la API.
        if (amount.scale() > 2 || amount.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new IllegalArgumentException(fieldName + " exceeds the supported precision");
        }
    }

    public void publish() {
        if (status == ServiceStatus.PUBLISHED) {
            throw new IllegalStateException("El servicio ya está publicado");
        }
        // Revalida incluso registros anteriores antes de ofrecerlos nuevamente.
        updateDetails(name, durationMinutes, currentPrice, currentDeposit);
        status = ServiceStatus.PUBLISHED;
    }

    public void deactivate() {
        if (status == ServiceStatus.INACTIVE) {
            throw new IllegalStateException("El servicio ya está inactivo");
        }
        status = ServiceStatus.INACTIVE;
    }

    public ServiceStatus getStatus() { return status; }

    public boolean isPublished() { return status == ServiceStatus.PUBLISHED; }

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
