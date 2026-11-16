package com.gestionesteticaintegral.payments.controller;

import com.gestionesteticaintegral.payments.dto.*;
import com.gestionesteticaintegral.payments.service.PaymentSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/payment-settings")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class PaymentSettingsController {
    private final PaymentSettingsService settings;
    @GetMapping public PaymentSettingsResponse get() { return settings.get(); }
    @PutMapping public PaymentSettingsResponse update(@Valid @RequestBody PaymentSettingsRequest request) {
        return settings.update(request);
    }
}
