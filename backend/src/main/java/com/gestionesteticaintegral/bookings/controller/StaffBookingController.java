package com.gestionesteticaintegral.bookings.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.bookings.dto.BookingReschedule;
import com.gestionesteticaintegral.bookings.dto.StaffAgenda;
import com.gestionesteticaintegral.bookings.service.StaffAgendaService;
import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.bookings.dto.StaffBookingCancellation;
import com.gestionesteticaintegral.bookings.service.StaffBookingCancellationService;
import com.gestionesteticaintegral.bookings.dto.CashBookingRejection;
import com.gestionesteticaintegral.bookings.dto.StaffBookingPending;
import com.gestionesteticaintegral.bookings.service.BookingRescheduleService;
import com.gestionesteticaintegral.bookings.service.StaffBookingService;
import com.gestionesteticaintegral.domain.Role;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/staff/bookings")
@PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
@RequiredArgsConstructor
public class StaffBookingController {
    private final StaffBookingService bookings;
    private final BookingRescheduleService reschedules;
    private final StaffAgendaService agenda;
    private final StaffBookingCancellationService cancellations;

    @GetMapping("/agenda")
    public StaffAgenda agenda(@AuthenticationPrincipal UUID userId, Authentication authentication,
            @RequestParam LocalDate from, @RequestParam LocalDate through,
            @RequestParam(required = false) UUID professionalId, @RequestParam(required = false) UUID serviceId,
            @RequestParam(required = false) BookingStatus status, @RequestParam(defaultValue = "false") boolean history) {
        return agenda.period(userId, role(authentication), professionalId, serviceId, status, from, through, history);
    }

    @GetMapping("/{bookingId}/agenda-detail")
    public StaffAgenda.Detail agendaDetail(@AuthenticationPrincipal UUID userId, Authentication authentication,
            @PathVariable UUID bookingId) {
        return agenda.detail(userId, role(authentication), bookingId);
    }

    @GetMapping("/{bookingId}/cancellation")
    public StaffBookingCancellation.Preview cancellationPreview(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @PathVariable UUID bookingId) {
        return cancellations.preview(userId, role(authentication), bookingId);
    }

    @PostMapping("/{bookingId}/cancellation")
    public StaffBookingCancellation.Result cancel(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @PathVariable UUID bookingId,
            @Valid @RequestBody StaffBookingCancellation.Request request) {
        return cancellations.cancel(userId, role(authentication), bookingId, request);
    }

    @GetMapping("/{bookingId}/reschedule")
    public BookingReschedule.Options rescheduleOptions(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @PathVariable UUID bookingId, @RequestParam LocalDate date) {
        return reschedules.options(userId, role(authentication), bookingId, date);
    }

    @PostMapping("/{bookingId}/reschedule")
    public BookingReschedule.Result reschedule(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @PathVariable UUID bookingId,
            @Valid @RequestBody BookingReschedule.Request request) {
        return reschedules.reschedule(userId, role(authentication), bookingId, request);
    }

    @GetMapping
    public List<StaffBookingPending> history(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @RequestParam(required = false) UUID professionalId) {
        return bookings.history(userId, role(authentication), professionalId);
    }

    @GetMapping("/pending")
    public List<StaffBookingPending> pending(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @RequestParam(required = false) UUID professionalId) {
        return bookings.pending(userId, role(authentication), professionalId);
    }

    @PostMapping("/{bookingId}/approve-cash")
    public ResponseEntity<Void> approveCash(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @PathVariable UUID bookingId) {
        bookings.approveCash(userId, role(authentication), bookingId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{bookingId}/reject-cash")
    public ResponseEntity<Void> rejectCash(@AuthenticationPrincipal UUID userId,
            Authentication authentication, @PathVariable UUID bookingId,
            @Valid @RequestBody CashBookingRejection request) {
        bookings.rejectCash(userId, role(authentication), bookingId, request.reason());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{bookingId}/approve-without-upfront")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> approveWithoutUpfront(@AuthenticationPrincipal UUID userId, @PathVariable UUID bookingId) {
        bookings.approveWithoutUpfrontPayment(userId, bookingId);
        return ResponseEntity.noContent().build();
    }

    private static Role role(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"))
                ? Role.ADMIN : Role.COLLABORATOR;
    }
}
