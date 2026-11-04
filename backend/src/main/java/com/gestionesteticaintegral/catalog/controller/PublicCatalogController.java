package com.gestionesteticaintegral.catalog.controller;

import java.time.LocalDate;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.catalog.service.PublicCatalogService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/catalog/public/services")
@RequiredArgsConstructor
public class PublicCatalogController {
    private final PublicCatalogService catalog;

    @GetMapping
    public List<ServiceResponse> list() { return catalog.list(); }

    @GetMapping("/{id}")
    public ServiceResponse detail(@PathVariable UUID id) { return catalog.detail(id); }

    @GetMapping("/{id}/availability")
    public List<PublicCatalogService.Slot> availability(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return catalog.availability(id, date);
    }
}
