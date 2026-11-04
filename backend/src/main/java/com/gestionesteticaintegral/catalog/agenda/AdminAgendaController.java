package com.gestionesteticaintegral.catalog.agenda;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/agenda")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('MANAGE_AGENDA')")
@RequiredArgsConstructor
public class AdminAgendaController {
    private final AgendaService service;
    public record Update(@NotNull @Min(-1) Long version, @NotNull @Valid AgendaDefinition definition) { }
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public AgendaService.Snapshot get() { return service.get(); }
    @PutMapping
    public AgendaService.Snapshot replace(@Valid @RequestBody Update request) {
        return service.replace(request.version(), request.definition());
    }
}
