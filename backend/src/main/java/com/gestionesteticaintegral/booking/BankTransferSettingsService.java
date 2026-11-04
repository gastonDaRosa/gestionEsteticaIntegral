package com.gestionesteticaintegral.booking;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.BankTransferSettings;
import com.gestionesteticaintegral.repository.BankTransferSettingsRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import lombok.RequiredArgsConstructor;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Service
@RequiredArgsConstructor
public class BankTransferSettingsService {
    private final BankTransferSettingsRepository settings;

    public record Details(boolean configured,
            @NotBlank @Size(max = 120) String bankName,
            @NotBlank @Size(max = 150) String accountHolder,
            @NotBlank @Size(max = 80) String accountType,
            @NotBlank @Size(max = 100) String accountNumber,
            @NotBlank @Size(max = 20) String currency,
            @Size(max = 1000) String instructions) {
        static Details from(BankTransferSettings value) {
            return new Details(true, value.getBankName(), value.getAccountHolder(),
                    value.getAccountType(), value.getAccountNumber(), value.getCurrency(),
                    value.getInstructions());
        }
    }

    @Transactional(readOnly = true)
    public Details current() {
        return settings.findById("MAIN").map(Details::from)
                .orElse(new Details(false, "", "", "", "", "", ""));
    }

    public BankTransferSettings configuredEntity() {
        return settings.findById("MAIN").orElseThrow(() ->
                new BusinessRuleException("BANK_TRANSFER_UNAVAILABLE",
                        "La transferencia aún no tiene datos bancarios configurados"));
    }

    @Transactional
    public Details update(Details input) {
        var current = settings.findById("MAIN").orElseGet(BankTransferSettings::forMainLocation);
        try {
            current.update(input.bankName(), input.accountHolder(), input.accountType(),
                    input.accountNumber(), input.currency(), input.instructions());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException("INVALID_BANK_DETAILS", exception.getMessage());
        }
        return Details.from(settings.save(current));
    }
}
