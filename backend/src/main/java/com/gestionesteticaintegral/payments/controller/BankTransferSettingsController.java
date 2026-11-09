package com.gestionesteticaintegral.payments.controller;

import com.gestionesteticaintegral.payments.dto.BankTransferSettingsDetails;

import com.gestionesteticaintegral.payments.service.BankTransferSettingsService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/bank-transfer-settings")
@RequiredArgsConstructor
public class BankTransferSettingsController {
    private final BankTransferSettingsService settings;

    @GetMapping
    public BankTransferSettingsDetails get() { return settings.current(); }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public BankTransferSettingsDetails update(
            @Valid @RequestBody BankTransferSettingsDetails request) {
        return settings.update(request);
    }
}
