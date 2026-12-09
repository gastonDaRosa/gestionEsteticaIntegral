package com.gestionesteticaintegral.domain;

import java.math.BigDecimal;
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
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/** One client's appointment with a qualified professional for one service. */
@Entity
@Table(name = "bookings", uniqueConstraints = @UniqueConstraint(
        name = "uk_bookings_client_request_key", columnNames = {"client_id", "request_key"}))
public class Booking {

    @Column(name = "requested_payment_amount", precision = 12, scale = 2, updatable = false)
    private BigDecimal requestedPaymentAmount;
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_choice", length = 20, updatable = false)
    private PaymentChoice paymentChoice;
    @Column(name = "payment_conditions_snapshot", length = 2000, updatable = false)
    private String paymentConditionsSnapshot;

    public void capturePaymentConditions(PaymentChoice choice, BigDecimal amount, String snapshot) {
        if (paymentConditionsSnapshot != null) throw new IllegalStateException("Las condiciones ya fueron acordadas");
        requireMoney(agreedPrice, amount);
        paymentChoice = Objects.requireNonNull(choice);
        requestedPaymentAmount = amount;
        paymentConditionsSnapshot = Objects.requireNonNull(snapshot);
        if (paymentMethod == PaymentMethod.NO_UPFRONT) {
            if (amount.signum() != 0) throw new IllegalArgumentException("La reserva requiere un pago");
            status = BookingStatus.PENDING_ADMIN_APPROVAL;
        }
    }

    public BigDecimal getRequestedPaymentAmount() {
        return requestedPaymentAmount != null ? requestedPaymentAmount
                : agreedDeposit.signum() > 0 ? agreedDeposit : agreedPrice;
    }
    public PaymentChoice getPaymentChoice() { return paymentChoice; }
    public String getPaymentConditionsSnapshot() { return paymentConditionsSnapshot; }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_bookings_client"))
    private Client client;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "professional_service_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_bookings_professional_service"))
    private ProfessionalService professionalService;

    @NotNull
    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "client_reschedule_count", nullable = false)
    private int clientRescheduleCount = 0;

    @NotNull
    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 45)
    private BookingStatus status;

    @Column(name = "held_until")
    private LocalDateTime heldUntil;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "agreed_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal agreedPrice;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 10, fraction = 2)
    @Column(name = "agreed_deposit", nullable = false, precision = 12, scale = 2)
    private BigDecimal agreedDeposit;

    /** Null only when a voucher session pays for the appointment. */
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 30)
    private PaymentMethod paymentMethod;

    /** Bank instructions agreed when this transfer booking was requested. */
    @Column(name = "transfer_bank_name", length = 120)
    private String transferBankName;
    @Column(name = "transfer_account_holder", length = 150)
    private String transferAccountHolder;
    @Column(name = "transfer_account_type", length = 80)
    private String transferAccountType;
    @Column(name = "transfer_account_number", length = 100)
    private String transferAccountNumber;
    @Column(name = "transfer_currency", length = 20)
    private String transferCurrency;
    @Column(name = "transfer_instructions", length = 1000)
    private String transferInstructions;

    /** Null for bookings created outside the autonomous payment request flow. */
    @Column(name = "request_key", updatable = false)
    private UUID requestKey;

    /** Immutable original input, so a later reprogramming does not change idempotency. */
    @Column(name = "request_signature", length = 128, updatable = false)
    private String requestSignature;
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    public static final int MAX_CLIENT_RESCHEDULES = 1;

    protected Booking() {
        // Required by JPA.
    }

    private Booking(Client client, ProfessionalService professionalService,
            LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime heldUntil,
            BigDecimal agreedPrice, BigDecimal agreedDeposit, PaymentMethod paymentMethod,
            BookingStatus status) {
        this.client = Objects.requireNonNull(client, "Client is required");
        this.professionalService = Objects.requireNonNull(professionalService,
                "Professional service is required");
        requireWindow(startsAt, endsAt);
        requireMoney(agreedPrice, agreedDeposit);
        if (!professionalService.isEnabled()) {
            throw new IllegalArgumentException("Professional service is disabled");
        }
        // Se valida al crear, sin impedir la gestión posterior de reservas existentes.
        if (!professionalService.getTreatmentService().isPublished()) {
            throw new IllegalArgumentException("El servicio no está publicado para nuevas reservas");
        }
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.heldUntil = heldUntil;
        this.agreedPrice = agreedPrice;
        this.agreedDeposit = agreedDeposit;
        this.paymentMethod = paymentMethod;
        this.status = status;
    }

    /** The application service must atomically verify the slot before saving. */
    public static Booking requestWithPayment(Client client, ProfessionalService offering,
            LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime heldUntil,
            BigDecimal agreedPrice, BigDecimal agreedDeposit, PaymentMethod method) {
        Objects.requireNonNull(method, "Payment method is required");
        BookingStatus initial = method == PaymentMethod.CASH
                ? BookingStatus.PENDING_CASH_APPROVAL : BookingStatus.PENDING_PAYMENT;
        if (heldUntil == null || !heldUntil.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Hold deadline must be in the future");
        }
        return new Booking(client, offering, startsAt, endsAt, heldUntil,
                agreedPrice, agreedDeposit, method, initial);
    }

    /** Autonomous request: keeps the original input for safe retries, even after reprogramming. */
    public static Booking requestWithPayment(Client client, ProfessionalService offering,
            LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime heldUntil,
            BigDecimal agreedPrice, BigDecimal agreedDeposit, PaymentMethod method,
            UUID requestKey, String requestSignature, LocalDateTime now) {
        Objects.requireNonNull(now, "Current time is required");
        if (heldUntil == null || !heldUntil.isAfter(now)) {
            throw new IllegalArgumentException("Hold deadline must be in the future");
        }
        UUID key = Objects.requireNonNull(requestKey, "Request key is required");
        if (requestSignature == null || requestSignature.isBlank() || requestSignature.length() > 128) {
            throw new IllegalArgumentException("Request signature is required and must fit in 128 characters");
        }
        BookingStatus initial = Objects.requireNonNull(method, "Payment method is required") == PaymentMethod.CASH
                ? BookingStatus.PENDING_CASH_APPROVAL : BookingStatus.PENDING_PAYMENT;
        var booking = new Booking(client, offering, startsAt, endsAt, heldUntil,
                agreedPrice, agreedDeposit, method, initial);
        booking.requestKey = key;
        booking.requestSignature = requestSignature;
        return booking;
    }

    /** Crea un turno confirmado con las condiciones verificadas por el personal. */
    public static Booking registerByStaff(Client client, ProfessionalService offering,
            LocalDateTime startsAt, LocalDateTime endsAt, BigDecimal price, BigDecimal requiredPayment,
            PaymentChoice choice, String conditions, UUID requestKey, String requestSignature) {
        boolean paid = requiredPayment.signum() > 0;
        var booking = new Booking(client, offering, startsAt, endsAt, null, price, requiredPayment,
                paid ? PaymentMethod.CASH : PaymentMethod.NO_UPFRONT,
                paid ? BookingStatus.PENDING_CASH_APPROVAL : BookingStatus.PENDING_PAYMENT);
        booking.requestKey = Objects.requireNonNull(requestKey);
        booking.requestSignature = Objects.requireNonNull(requestSignature);
        booking.capturePaymentConditions(choice, requiredPayment, conditions);
        booking.confirm();
        return booking;
    }

    /** The voucher service must reserve exactly one matching session atomically. */
    public static Booking requestWithVoucher(Client client, ProfessionalService offering,
            LocalDateTime startsAt, LocalDateTime endsAt, BigDecimal agreedPrice) {
        return new Booking(client, offering, startsAt, endsAt, null,
                agreedPrice, BigDecimal.ZERO, null, BookingStatus.CONFIRMED);
    }

    public void awaitTransferValidation() {
        if (status != BookingStatus.PENDING_PAYMENT || paymentMethod != PaymentMethod.BANK_TRANSFER) {
            throw new IllegalStateException("A pending bank transfer is required");
        }
        status = BookingStatus.PENDING_TRANSFER_VALIDATION;
    }

    public void awaitTransferValidation(LocalDateTime validationDeadline) {
        awaitTransferValidation();
        Objects.requireNonNull(validationDeadline, "Validation deadline is required");
        heldUntil = validationDeadline.isAfter(startsAt) ? startsAt : validationDeadline;
    }

    public void captureTransferDetails(BankTransferSettings settings) {
        if (paymentMethod != PaymentMethod.BANK_TRANSFER)
            throw new IllegalStateException("Bank instructions belong only to transfer bookings");
        Objects.requireNonNull(settings, "Bank transfer settings are required");
        transferBankName = settings.getBankName();
        transferAccountHolder = settings.getAccountHolder();
        transferAccountType = settings.getAccountType();
        transferAccountNumber = settings.getAccountNumber();
        transferCurrency = settings.getCurrency();
        transferInstructions = settings.getInstructions();
    }

    public void confirm() {
        if (status != BookingStatus.PENDING_PAYMENT
                && status != BookingStatus.PENDING_TRANSFER_VALIDATION
                && status != BookingStatus.PENDING_CASH_APPROVAL
                && status != BookingStatus.PENDING_ADMIN_APPROVAL) {
            throw new IllegalStateException("The booking cannot be confirmed from its current state");
        }
        status = BookingStatus.CONFIRMED;
        heldUntil = null;
    }

    /** Called only after the application service rechecks the expired slot. */
    public void confirmExpiredAfterAvailabilityCheck() {
        if (status != BookingStatus.EXPIRED) {
            throw new IllegalStateException("Only an expired booking needs slot revalidation");
        }
        status = BookingStatus.CONFIRMED;
        heldUntil = null;
    }

    public void expire(LocalDateTime now) {
        Objects.requireNonNull(now, "Current time is required");
        if (heldUntil == null || now.isBefore(heldUntil)
                || status != BookingStatus.PENDING_PAYMENT
                && status != BookingStatus.PENDING_TRANSFER_VALIDATION
                && status != BookingStatus.PENDING_CASH_APPROVAL
                && status != BookingStatus.PENDING_ADMIN_APPROVAL) {
            throw new IllegalStateException("This booking cannot expire yet");
        }
        status = BookingStatus.EXPIRED;
        // Keep the original deadline for late-payment audit and incident follow-up.
    }

    public void rejectOnlinePayment() {
        if (status != BookingStatus.PENDING_PAYMENT || paymentMethod != PaymentMethod.MERCADO_PAGO)
            throw new IllegalStateException("Only a pending online booking can be rejected");
        status = BookingStatus.PAYMENT_REJECTED;
        heldUntil = null;
    }

    public void reschedule(LocalDateTime startsAt, LocalDateTime endsAt) {
        if (status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("Only confirmed bookings can be rescheduled");
        }
        requireWindow(startsAt, endsAt);
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    public void rescheduleByClient(LocalDateTime startsAt, LocalDateTime endsAt) {
        if (status != BookingStatus.CONFIRMED && status != BookingStatus.PENDING_TRANSFER_VALIDATION) {
            throw new IllegalStateException("Only confirmed or pending-validation bookings can be rescheduled by the client");
        }
        if (clientRescheduleCount > 0) {
            throw new IllegalStateException("The booking was already rescheduled by the client");
        }
        requireWindow(startsAt, endsAt);
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        clientRescheduleCount++;
    }

    public void rejectCash() {
        if (status != BookingStatus.PENDING_CASH_APPROVAL || paymentMethod != PaymentMethod.CASH) {
            throw new IllegalStateException("Only pending cash requests can be rejected");
        }
        status = BookingStatus.CASH_REJECTED;
        heldUntil = null;
    }

    public void cancelByClient(LocalDateTime cancelledAt, String reason) {
        cancel(cancelledAt, reason, BookingStatus.CANCELLED_BY_CLIENT);
    }

    public void cancelByBusiness(LocalDateTime cancelledAt, String reason) {
        cancel(cancelledAt, reason, BookingStatus.CANCELLED_BY_BUSINESS);
    }

    private void cancel(LocalDateTime when, String reason, BookingStatus cancelledStatus) {
        Objects.requireNonNull(when, "Cancellation time is required");
        if (status == BookingStatus.ATTENDED || status == BookingStatus.NO_SHOW
                || status == BookingStatus.EXPIRED
                || status == BookingStatus.PAYMENT_REJECTED
                || status == BookingStatus.CASH_REJECTED
                || status == BookingStatus.CANCELLED_BY_CLIENT
                || status == BookingStatus.CANCELLED_BY_BUSINESS) {
            throw new IllegalStateException("A completed booking cannot be cancelled");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new IllegalArgumentException("A cancellation reason of at most 500 characters is required");
        }
        status = cancelledStatus;
        cancelledAt = when;
        cancellationReason = reason.trim();
        heldUntil = null;
    }

    public void awaitAttendanceConfirmation(LocalDateTime now) {
        Objects.requireNonNull(now, "Current time is required");
        if (status != BookingStatus.CONFIRMED || now.isBefore(endsAt)) {
            throw new IllegalStateException("Attendance confirmation is not due");
        }
        status = BookingStatus.PENDING_ATTENDANCE_CONFIRMATION;
    }

    public void recordOutcome(AttendanceOutcome outcome) {
        Objects.requireNonNull(outcome, "Attendance outcome is required");
        if (status != BookingStatus.PENDING_ATTENDANCE_CONFIRMATION) {
            throw new IllegalStateException("The booking is not awaiting attendance confirmation");
        }
        status = outcome == AttendanceOutcome.ATTENDED
                ? BookingStatus.ATTENDED : BookingStatus.NO_SHOW;
    }

    private static void requireWindow(LocalDateTime startsAt, LocalDateTime endsAt) {
        Objects.requireNonNull(startsAt, "Start time is required");
        Objects.requireNonNull(endsAt, "End time is required");
        if (!startsAt.isBefore(endsAt)) {
            throw new IllegalArgumentException("Start time must precede end time");
        }
    }

    private static void requireMoney(BigDecimal price, BigDecimal deposit) {
        Objects.requireNonNull(price, "Agreed price is required");
        Objects.requireNonNull(deposit, "Agreed deposit is required");
        if (price.signum() < 0 || deposit.signum() < 0 || deposit.compareTo(price) > 0) {
            throw new IllegalArgumentException("Agreed price and deposit are inconsistent");
        }
    }

    public UUID getId() { return id; }
    public Client getClient() { return client; }
    public ProfessionalService getProfessionalService() { return professionalService; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public BookingStatus getStatus() { return status; }
    public LocalDateTime getHeldUntil() { return heldUntil; }
    public BigDecimal getAgreedPrice() { return agreedPrice; }
    public BigDecimal getAgreedDeposit() { return agreedDeposit; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public String getTransferBankName() { return transferBankName; }
    public String getTransferAccountHolder() { return transferAccountHolder; }
    public String getTransferAccountType() { return transferAccountType; }
    public String getTransferAccountNumber() { return transferAccountNumber; }
    public String getTransferCurrency() { return transferCurrency; }
    public String getTransferInstructions() { return transferInstructions; }
    public UUID getRequestKey() { return requestKey; }
    public String getRequestSignature() { return requestSignature; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
    public int  getClientRescheduleCount() { return clientRescheduleCount; }
}
