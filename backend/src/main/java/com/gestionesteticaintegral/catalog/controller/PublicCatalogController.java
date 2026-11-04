package com.gestionesteticaintegral.catalog.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.catalog.service.PublicCatalogService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/catalog/public/services")
@RequiredArgsConstructor
public class PublicCatalogController {
    private final PublicCatalogService catalog;

    @GetMapping
    public List<ServiceResponse> services() { return catalog.services(); }

    @GetMapping("/{id}")
    public ServiceResponse service(@PathVariable UUID id) { return catalog.service(id); }

    @GetMapping("/{id}/professionals")
    public List<PublicCatalogService.ProfessionalOption> professionals(@PathVariable UUID id) {
        return catalog.professionals(id);
    }

    @GetMapping("/{id}/availability")
    public List<PublicCatalogService.Slot> availability(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return catalog.availability(id, date);
    }
}
