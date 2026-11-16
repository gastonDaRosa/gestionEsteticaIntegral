package com.gestionesteticaintegral.payments.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.math.BigDecimal;

public record PaymentSettingsRequest(@NotNull Boolean transferEnabled, @NotNull Boolean cashEnabled,
        @NotNull Boolean mercadoPagoEnabled,
        @NotNull @DecimalMin("1") @DecimalMax("2147483647") @Digits(integer = 10, fraction = 0) BigDecimal paymentHoldHours,
        @NotNull @DecimalMin("1") @DecimalMax("2147483647") @Digits(integer = 10, fraction = 0) BigDecimal approvalHoldHours,
        @NotNull @PositiveOrZero Long version,
        @NotNull List<@NotNull @Valid BankTransferSettingsDetails> accounts) { }
