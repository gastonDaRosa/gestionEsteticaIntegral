package com.gestionesteticaintegral.payments.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.gestionesteticaintegral.payments.dto.*;
import com.gestionesteticaintegral.payments.service.PaymentConditionsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/services/{serviceId}/payment-conditions")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPaymentConditionsController {
    private final PaymentConditionsService conditions;
    @GetMapping
    public PaymentConditionsResponse get(@PathVariable UUID serviceId) { return conditions.get(serviceId); }
    @PutMapping
    public PaymentConditionsResponse update(@PathVariable UUID serviceId, @Valid @RequestBody PaymentConditionsRequest request) {
        return conditions.update(serviceId, request);
    }
    @GetMapping("/history")
    public List<PaymentConditionsRevisionResponse> history(@PathVariable UUID serviceId) {
        return conditions.history(serviceId);
    }
}
