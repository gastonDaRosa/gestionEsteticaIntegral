package com.gestionesteticaintegral.bookings.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.gestionesteticaintegral.domain.BookingCancellationPolicy.VoucherSessionEffect;
import com.gestionesteticaintegral.domain.PaymentMethod;
import com.gestionesteticaintegral.domain.PaymentStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class StaffBookingCancellation {
    private StaffBookingCancellation() { }

    public record PaymentDetail(UUID id, PaymentMethod method, PaymentStatus status, BigDecimal amount) { }

    public record Preview(StaffBookingPending booking, boolean cancellable, String restriction,
            List<PaymentDetail> payments, BigDecimal refundAmount, int reservedSessions, String reviewToken) { }

    public record Request(@NotBlank @Size(max = 64) String reviewToken,
            @NotBlank @Size(max = 500) String reason, VoucherSessionEffect voucherEffect) { }

    public record Result(Preview current, boolean cancelled, boolean noticeQueued) { }
}
