package com.gestionesteticaintegral.bookings.service;

import com.gestionesteticaintegral.bookings.dto.BookingPreviewResponse;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/** Read-only summary for an already selected CU01 slot; the POST revalidates it. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingPreviewService {
    private final ProfessionalServiceRepository offerings;
    private final AgendaService agenda;
    private final com.gestionesteticaintegral.payments.service.PaymentSettingsService paymentSettings;
    private final com.gestionesteticaintegral.payments.service.MercadoPagoOrdersClient mercadoPago;

    public BookingPreviewResponse preview(UUID professionalServiceId, LocalDateTime startsAt) {
        var offering = offerings.findById(professionalServiceId)
                .filter(item -> item.isEnabled() && item.getTreatmentService().isPublished())
                .orElseThrow(() -> new ResourceNotFoundException("Tratamiento y profesional no disponibles"));
        var treatment = offering.getTreatmentService();
        var endsAt = startsAt.plusMinutes(treatment.getDurationMinutes());
        if (!agenda.isAvailable(professionalServiceId, startsAt, endsAt)) {
            throw new ConflictException("SLOT_UNAVAILABLE",
                    "El profesional no está disponible en el horario seleccionado");
        }
        return new BookingPreviewResponse(professionalServiceId, treatment.getName(),
                offering.getProfessional().getName(), startsAt, endsAt,
                treatment.getDurationMinutes(), treatment.getCurrentPrice(),
                treatment.getCurrentDeposit(), com.gestionesteticaintegral.payments.dto.PaymentConditionsResponse
                        .from(treatment, paymentSettings.current(), paymentSettings.accounts(), mercadoPago.isConfigured()));
    }
}
