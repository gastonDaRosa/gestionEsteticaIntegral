package com.gestionesteticaintegral.catalog.agenda;

import java.time.*;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.repository.TreatmentServiceRepository;
import com.gestionesteticaintegral.shared.exception.*;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AgendaService {
    private final AgendaRepository repository;
    private final AgendaBookingRepository bookings;
    private final TreatmentServiceRepository services;
    private final Clock agendaClock;
    @Value("${app.business-rules.minimum-booking-advance-days:1}") private int defaultAdvanceDays;

    static final List<BookingStatus> ACTIVE = List.of(BookingStatus.PENDING_PAYMENT,
            BookingStatus.PENDING_TRANSFER_VALIDATION, BookingStatus.PENDING_CASH_APPROVAL,
            BookingStatus.CONFIRMED, BookingStatus.PENDING_ATTENDANCE_CONFIRMATION);

    public record Snapshot(long version, AgendaDefinition definition) { }

    public Snapshot get() {
        return repository.findById(1L).map(this::snapshot)
                .orElseGet(() -> new Snapshot(-1, AgendaDefinition.empty(defaultAdvanceDays)));
    }

    @Transactional
    public Snapshot replace(long expectedVersion, AgendaDefinition definition) {
        var current = repository.lockConfiguration().orElse(null);
        if ((current == null ? -1 : current.getVersion()) != expectedVersion)
            throw new ConflictException("AGENDA_CHANGED", "La agenda cambió. Recargá los datos antes de guardar");
        AgendaRules.validate(definition);
        var allowed = definition.restrictions().stream().flatMap(r -> r.serviceIds().stream()).collect(java.util.stream.Collectors.toSet());
        var published = services.findAllById(allowed);
        if (published.size() != allowed.size() || published.stream().anyMatch(service -> !service.isPublished()))
            throw new BusinessRuleException("UNAVAILABLE_SERVICES", "La restricción solo admite servicios publicados existentes");

        var now = LocalDateTime.now(agendaClock);
        // Only future/current reservations matter. Lead time never invalidates an existing reservation.
        for (var booking : bookings.overlapping(now, LocalDateTime.of(9999, 12, 31, 23, 59), ACTIVE)) {
            if (!AgendaRules.permits(definition, booking.getProfessionalService().getTreatmentService().getId(),
                    booking.getStartsAt(), booking.getEndsAt()))
                throw new ConflictException("EXISTING_BOOKINGS",
                        "La configuración afecta reservas vigentes. Modificá el período o cancelá; no se alteraron las reservas");
        }
        boolean firstSave = current == null;
        if (firstSave) current = new AgendaConfiguration(definition);
        else current.replace(definition);
        try {
            return snapshot(repository.saveAndFlush(current));
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            // Concurrent first saves have no row to lock yet. Only a duplicate PK is an edit conflict.
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (firstSave && cause instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()))
                    throw new ConflictException("AGENDA_CHANGED", "La agenda cambió. Recargá los datos antes de guardar");
            }
            throw exception;
        }
    }

    /** CU01: checks the whole treatment interval, publication, lead time and occupied centre agenda. */
    public boolean isAvailable(UUID serviceId, LocalDateTime start, LocalDateTime end) {
        return available(get().definition(), serviceId, start, end);
    }

    /** CU02: call INSIDE the reservation transaction before saving; holds the same configuration lock as edits.
     * All reservation writers must use this entry point to serialize availability checks and inserts. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void requireAvailableForBooking(UUID serviceId, LocalDateTime start, LocalDateTime end) {
        var definition = repository.lockConfiguration().orElseThrow(() ->
                new BusinessRuleException("AGENDA_NOT_CONFIGURED", "La agenda aún no está configurada")).getDefinition();
        if (!available(definition, serviceId, start, end))
            throw new ConflictException("SLOT_UNAVAILABLE", "El servicio no está disponible en el horario seleccionado");
    }

    private boolean available(AgendaDefinition definition, UUID serviceId, LocalDateTime start, LocalDateTime end) {
        if (serviceId == null || start == null || end == null || !start.isBefore(end)) return false;
        var service = services.findById(serviceId).orElse(null);
        if (service == null || !service.isPublished()
                || !start.plusMinutes(service.getDurationMinutes()).equals(end)) return false;
        return AgendaRules.meetsAdvance(definition, start, agendaClock)
                && AgendaRules.permits(definition, serviceId, start, end)
                && bookings.overlapping(start, end, ACTIVE).isEmpty();
    }

    private Snapshot snapshot(AgendaConfiguration configuration) {
        return new Snapshot(configuration.getVersion(), configuration.getDefinition());
    }
}
