package com.gestionesteticaintegral.payments.controller;

import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import com.gestionesteticaintegral.payments.service.PaymentProcessingQueryService;
import com.gestionesteticaintegral.payments.dto.*;
import lombok.RequiredArgsConstructor;

@RestController @RequestMapping("/admin/mercado-pago") @PreAuthorize("hasRole('ADMIN')") @RequiredArgsConstructor
public class PaymentProcessingController {
    private final PaymentProcessingQueryService queries;
    @GetMapping("/verifications")
    public List<PaymentVerificationResponse> verifications(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "true") boolean reviewOnly) { return queries.verifications(page, reviewOnly); }
    @GetMapping("/continuations")
    public List<PaymentContinuationResponse> continuations(@RequestParam(defaultValue = "0") int page) { return queries.continuations(page); }
    @PostMapping("/continuations/{id}/retry")
    public PaymentContinuationResponse retry(@PathVariable java.util.UUID id) { return queries.retry(id); }
}
