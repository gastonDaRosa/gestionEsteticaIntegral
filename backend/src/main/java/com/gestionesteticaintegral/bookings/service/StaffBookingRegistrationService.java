package com.gestionesteticaintegral.bookings.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.bookings.dto.StaffBookingRegistration.Offering;
import com.gestionesteticaintegral.bookings.dto.StaffBookingRegistration.Preview;
import com.gestionesteticaintegral.bookings.dto.StaffBookingRegistration.Request;
import com.gestionesteticaintegral.bookings.dto.StaffBookingRegistration.Result;
import com.gestionesteticaintegral.clients.service.BookingClientService;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.PaymentChoice;
import com.gestionesteticaintegral.domain.PaymentMode;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.payments.service.StaffBookingPaymentService;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.BookingRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.ProfessionalServiceRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ConflictException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffBookingRegistrationService {
    private final BookingRepository bookings;
    private final ClientRepository clients;
    private final UserRepository users;
    private final ProfessionalServiceRepository offerings;
    private final AuditLogRepository auditLogs;
    private final AgendaService agenda;
    private final StaffBookingPaymentService payments;
    private final EntityManager entities;
    private final Clock agendaClock;

    public List<Offering> offerings(UUID actorId) {
        User actor = requireActor(actorId);
        return offerings.findForStaffRegistration(actor.getRole() == Role.ADMIN ? null : actorId).stream()
                .filter(StaffBookingRegistrationService::isBookable).map(StaffBookingRegistrationService::offeringView).toList();
    }

    public List<LocalDateTime> starts(UUID actorId, UUID offeringId, LocalDate date) {
        var offering = requireOffering(requireActor(actorId), offeringId);
        var now = LocalDateTime.now(agendaClock);
        return agenda.availableStarts(offering, date).stream().filter(start -> start.isAfter(now)).toList();
    }

    public Preview preview(UUID actorId, UUID clientId, UUID offeringId, LocalDateTime start) {
        var offering = requireOffering(requireActor(actorId), offeringId);
        var client = clients.findById(clientId).orElseThrow(StaffBookingRegistrationService::clientNotFound);
        var summary = summary(client, offering, start);
        if (!start.isAfter(LocalDateTime.now(agendaClock))) throw slotUnavailable();
        agenda.validateStaffRegistrationSlot(offeringId, start, summary.endsAt());
        return summary;
    }

    @Transactional
    public Result register(UUID actorId, Request request) {
        var actor = requireActor(actorId);
        var client = clients.lockById(request.clientId()).orElseThrow(StaffBookingRegistrationService::clientNotFound);
        var signature = "staff|" + actorId + "|" + request.offeringId() + "|" + request.startsAt()
                + "|" + request.conditionsVersion() + "|" + request.cashReceived();
        var previous = bookings.findByClientAndRequestKey(client.getId(), request.requestKey()).orElse(null);
        if (previous != null) {
            if (!signature.equals(previous.getRequestSignature())) {
                throw new ConflictException("IDEMPOTENCY_KEY_REUSED", "La clave ya se usó para otra reserva");
            }
            return result(previous, payments.status(previous.getId()));
        }

        var offering = requireOffering(actor, request.offeringId());
        var treatment = offering.getTreatmentService();
        entities.refresh(treatment, LockModeType.PESSIMISTIC_READ);
        if (treatment.getVersion() != request.conditionsVersion()) {
            throw new ConflictException("PAYMENT_CONDITIONS_CHANGED", "Las condiciones cambiaron. Revisá el resumen actualizado");
        }
        var summary = summary(client, offering, request.startsAt());
        boolean requiresCash = summary.requiredPayment().signum() > 0;
        if (requiresCash != request.cashReceived()) {
            throw new BusinessRuleException("INVALID_CASH_RECEIPT", "Confirmá únicamente el importe efectivamente recibido");
        }
        // CU02 mantiene este mismo bloqueo de agenda hasta el fin de la transacción.
        agenda.lockForPaymentProcessing();
        entities.refresh(offering);
        agenda.validateStaffRegistrationSlot(offering.getId(), summary.startsAt(), summary.endsAt());
        var now = LocalDateTime.now(agendaClock);
        if (!summary.startsAt().isAfter(now)) throw slotUnavailable();

        var conditions = treatment.getPaymentConditions();
        var choice = conditions.getMode() == PaymentMode.FULL_PAYMENT ? PaymentChoice.FULL : PaymentChoice.DEPOSIT;
        var booking = bookings.saveAndFlush(Booking.registerByStaff(client, offering, summary.startsAt(),
                summary.endsAt(), summary.price(), summary.requiredPayment(), choice,
                "source=STAFF;" + conditions.snapshot(summary.price()), request.requestKey(), signature));
        var paymentStatus = requiresCash ? payments.recordCashReceipt(booking, now) : null;
        auditLogs.save(new AuditLog(actor, "Booking:REGISTER_BY_STAFF", booking.getId(), null,
                booking.getStatus().name(), agendaClock.instant()));
        return result(booking, paymentStatus);
    }

    private User requireActor(UUID actorId) {
        return users.findById(actorId).filter(user -> user.getStatus() == UserStatus.ACTIVE
                && (user.getRole() == Role.ADMIN || user.getRole() == Role.COLLABORATOR
                        && user.getPermissions().contains(User.Permission.MANAGE_AGENDA)))
                .orElseThrow(() -> new AccessDeniedException("No tenés permiso para registrar reservas"));
    }

    private ProfessionalService requireOffering(User actor, UUID id) {
        return offerings.findById(id).filter(StaffBookingRegistrationService::isBookable)
                .filter(offering -> actor.getRole() == Role.ADMIN
                        || actor.getId().equals(offering.getProfessional().getUser().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Servicio y profesional no disponibles"));
    }

    private static boolean isBookable(ProfessionalService offering) {
        var professional = offering.getProfessional().getUser();
        return offering.isEnabled() && offering.getTreatmentService().isPublished()
                && professional.getStatus() == UserStatus.ACTIVE && professional.getRole().canBeProfessional();
    }

    private static Offering offeringView(ProfessionalService offering) {
        return new Offering(offering.getId(), offering.getTreatmentService().getName(), offering.getProfessional().getName());
    }

    private static Preview summary(Client client, ProfessionalService offering, LocalDateTime start) {
        var treatment = offering.getTreatmentService();
        var price = treatment.getCurrentPrice();
        return new Preview(BookingClientService.view(client).name(), offeringView(offering), start,
                start.plusMinutes(treatment.getDurationMinutes()), price,
                treatment.getPaymentConditions().requiredAmount(price), treatment.getConditions(), treatment.getVersion());
    }

    private static Result result(Booking booking, PaymentStatus paymentStatus) {
        return new Result(booking.getId(), booking.getStartsAt(), booking.getStatus(), paymentStatus);
    }

    private static ResourceNotFoundException clientNotFound() {
        return new ResourceNotFoundException("Cliente no encontrado");
    }

    private static ConflictException slotUnavailable() {
        return new ConflictException("SLOT_UNAVAILABLE", "El horario ya no está disponible o tiene una restricción");
    }
}
