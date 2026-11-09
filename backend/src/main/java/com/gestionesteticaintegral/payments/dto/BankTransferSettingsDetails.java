package com.gestionesteticaintegral.payments.dto;

import com.gestionesteticaintegral.domain.BankTransferSettings;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BankTransferSettingsDetails(boolean configured,
        @NotBlank @Size(max = 120) String bankName,
        @NotBlank @Size(max = 150) String accountHolder,
        @NotBlank @Size(max = 80) String accountType,
        @NotBlank @Size(max = 100) String accountNumber,
        @NotBlank @Size(max = 20) String currency,
        @Size(max = 1000) String instructions) {
    public static BankTransferSettingsDetails from(BankTransferSettings value) {
        return new BankTransferSettingsDetails(true, value.getBankName(), value.getAccountHolder(),
                value.getAccountType(), value.getAccountNumber(), value.getCurrency(),
                value.getInstructions());
    }
}
