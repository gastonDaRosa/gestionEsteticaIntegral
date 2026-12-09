package com.gestionesteticaintegral.payments.controller;

import com.gestionesteticaintegral.payments.service.MercadoPagoCheckoutService;
import com.gestionesteticaintegral.payments.dto.MercadoPagoCheckoutResponse;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import com.gestionesteticaintegral.payments.dto.OnlinePaymentHistoryResponse;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/bookings/{bookingId}/mercado-pago")
@RequiredArgsConstructor
public class MercadoPagoCheckoutController {
    private final MercadoPagoCheckoutService checkouts;

    @PostMapping("/checkout")
    public MercadoPagoCheckoutResponse start(
            @AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId) {
        return checkouts.start(userId, bookingId);
    }
    @GetMapping("/attempts")
    public OnlinePaymentHistoryResponse history(@AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId) {
        return checkouts.history(userId, bookingId);
    }
}
