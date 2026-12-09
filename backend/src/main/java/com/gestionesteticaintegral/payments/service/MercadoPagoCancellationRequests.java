package com.gestionesteticaintegral.payments.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.gestionesteticaintegral.repository.MercadoPagoOrderRepository;

import lombok.RequiredArgsConstructor;

/**
 * Pide cancelar en Mercado Pago las órdenes impagas de una reserva que venció o se canceló. Se llama dentro de la
 * transacción que cambia la reserva, con la reserva ya bloqueada: el pedido queda guardado con ese mismo commit y
 * {@link MercadoPagoOrderCancellationService} lo ejecuta después. No cambia el pago ni la reserva.
 */
@Component
@RequiredArgsConstructor
public class MercadoPagoCancellationRequests {
    private final MercadoPagoOrderRepository orders;

    public void requestFor(UUID bookingId, LocalDateTime now) {
        for (var order : orders.findAllByBookingIdOrderByAttemptNumberDesc(bookingId)) {
            if (!order.isReady() || !order.getAttemptStatus().isActive()) continue;
            orders.lockById(order.getId()).ifPresent(locked -> locked.requestCancellation(now));
        }
    }
}
