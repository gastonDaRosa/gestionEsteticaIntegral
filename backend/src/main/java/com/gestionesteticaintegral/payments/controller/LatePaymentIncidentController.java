package com.gestionesteticaintegral.payments.controller;


import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.LatePaymentIncident;
import com.gestionesteticaintegral.domain.LatePaymentIncidentStatus;
import com.gestionesteticaintegral.repository.LatePaymentIncidentRepository;

import lombok.RequiredArgsConstructor;

/** In-app alert for administration even when no WhatsApp number is configured. */
@RestController
@RequestMapping("/admin/payment-incidents")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class LatePaymentIncidentController {
    private final LatePaymentIncidentRepository incidents;

    public record Incident(UUID id, UUID bookingId, String clientName, String clientPhone,
            String serviceName, BigDecimal amount, String reason,
            LatePaymentIncidentStatus status, LocalDateTime createdAt,
            LocalDateTime followUpDueAt) {
        static Incident from(LatePaymentIncident value) {
            var booking = value.getBooking();
            var client = booking.getClient();
            return new Incident(value.getId(), booking.getId(),
                    client.getFirstName() + " " + (client.getLastName() == null ? "" : client.getLastName()),
                    client.getUser().getPhone(),
                    booking.getProfessionalService().getTreatmentService().getName(),
                    value.getPayment().getAmount(), value.getReason(), value.getStatus(),
                    value.getCreatedAt(), value.getFollowUpDueAt());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<Incident> open() {
        return incidents.findByStatusInOrderByCreatedAtDesc(List.of(
                LatePaymentIncidentStatus.OPEN, LatePaymentIncidentStatus.OVERDUE))
                .stream().filter(value -> value.getBooking().getStatus() != BookingStatus.CANCELLED_BY_BUSINESS)
                .map(Incident::from).toList();
    }
}
