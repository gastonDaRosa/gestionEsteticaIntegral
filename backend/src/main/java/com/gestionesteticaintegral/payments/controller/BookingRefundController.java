package com.gestionesteticaintegral.payments.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.payments.service.BookingRefundService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/booking-refunds")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class BookingRefundController {
    private final BookingRefundService refunds;

    public record Request(@NotBlank @Size(max = 500) String reference) { }

    @GetMapping
    public List<BookingRefundService.Pending> pending() {
        return refunds.pending();
    }

    @PostMapping("/{bookingId}/{paymentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void record(@AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId,
            @PathVariable UUID paymentId, @Valid @RequestBody Request request) {
        refunds.recordRefund(userId, bookingId, paymentId, request.reference());
    }
}
