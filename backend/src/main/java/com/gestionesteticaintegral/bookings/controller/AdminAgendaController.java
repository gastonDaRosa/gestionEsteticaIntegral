package com.gestionesteticaintegral.bookings.controller;

import com.gestionesteticaintegral.bookings.dto.AdminAgendaUpdate;
import com.gestionesteticaintegral.bookings.dto.AgendaSnapshot;

import com.gestionesteticaintegral.bookings.service.AgendaService;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/agenda")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('MANAGE_AGENDA')")
@RequiredArgsConstructor
public class AdminAgendaController {
    private final AgendaService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public AgendaSnapshot get() { return service.get(); }
    @PutMapping
    public AgendaSnapshot replace(@Valid @RequestBody AdminAgendaUpdate request) {
        return service.replace(request.version(), request.definition());
    }
}
