package com.gestionesteticaintegral.bookings.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.gestionesteticaintegral.bookings.dto.StaffBookingRegistration.*;
import com.gestionesteticaintegral.bookings.service.StaffBookingRegistrationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/staff/booking-registration")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('MANAGE_AGENDA')")
@RequiredArgsConstructor
public class StaffBookingRegistrationController {
    private final StaffBookingRegistrationService registration;

    @GetMapping("/offerings")
    public List<Offering> offerings(@AuthenticationPrincipal UUID actorId) {
        return registration.offerings(actorId);
    }

    @GetMapping("/starts")
    public List<LocalDateTime> starts(@AuthenticationPrincipal UUID actorId,
            @RequestParam UUID offeringId, @RequestParam LocalDate date) {
        return registration.starts(actorId, offeringId, date);
    }

    @GetMapping("/preview")
    public Preview preview(@AuthenticationPrincipal UUID actorId, @RequestParam UUID clientId,
            @RequestParam UUID offeringId, @RequestParam LocalDateTime startsAt) {
        return registration.preview(actorId, clientId, offeringId, startsAt);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Result register(@AuthenticationPrincipal UUID actorId, @Valid @RequestBody Request request) {
        return registration.register(actorId, request);
    }
}
