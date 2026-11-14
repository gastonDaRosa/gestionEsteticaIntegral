package com.gestionesteticaintegral.payments.dto;

import java.math.BigDecimal;
import com.gestionesteticaintegral.domain.*;
import jakarta.validation.constraints.*;

public record PaymentConditionsRequest(@NotNull PaymentMode paymentMode,
        DepositType depositType, @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal depositValue,
        @NotNull Boolean transferEnabled, @NotNull Boolean cashEnabled, @NotNull Boolean mercadoPagoEnabled,
        @NotNull @PositiveOrZero Long version) { }
