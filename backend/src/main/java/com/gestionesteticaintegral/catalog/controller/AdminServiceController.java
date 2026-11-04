package com.gestionesteticaintegral.catalog.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.gestionesteticaintegral.catalog.dto.ServiceRequest;
import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.catalog.service.ServiceManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/services")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('MANAGE_SERVICES')")
@RequiredArgsConstructor
public class AdminServiceController {
    private final ServiceManagementService service;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('MANAGE_SERVICES') or hasAuthority('MANAGE_AGENDA')")
    public List<ServiceResponse> list() { return service.list(); }

    @GetMapping("/{id}")
    public ServiceResponse get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping
    public ResponseEntity<ServiceResponse> create(@Valid @RequestBody ServiceRequest request) {
        var response = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/admin/services/" + response.id())).body(response);
    }

    @PutMapping("/{id}")
    public ServiceResponse update(@PathVariable UUID id, @Valid @RequestBody ServiceRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/publish")
    public ServiceResponse publish(@PathVariable UUID id) { return service.publish(id); }

    @PostMapping("/{id}/deactivate")
    public ServiceResponse deactivate(@PathVariable UUID id) { return service.deactivate(id); }
}
