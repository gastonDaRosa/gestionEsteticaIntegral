package com.gestionesteticaintegral.payments.controller;

import com.gestionesteticaintegral.payments.service.MercadoPagoCheckoutService;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/bookings/{bookingId}/mercado-pago")
@RequiredArgsConstructor
public class MercadoPagoCheckoutController {
    private final MercadoPagoCheckoutService checkouts;

    @PostMapping("/checkout")
    public MercadoPagoCheckoutService.Checkout start(
            @AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId) {
        return checkouts.start(userId, bookingId);
    }
}
