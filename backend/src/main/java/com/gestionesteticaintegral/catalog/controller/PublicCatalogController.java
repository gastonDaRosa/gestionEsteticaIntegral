package com.gestionesteticaintegral.catalog.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import java.time.Duration;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.catalog.dto.ServiceResponse;
import com.gestionesteticaintegral.catalog.service.PublicCatalogService;
import com.gestionesteticaintegral.catalog.service.ServiceImageService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/catalog/public/services")
@RequiredArgsConstructor
public class PublicCatalogController {
    private final PublicCatalogService catalog;
    private final ServiceImageService images;

    @GetMapping
    public List<ServiceResponse> list() { return catalog.list(); }

    @GetMapping("/{id}")
    public ServiceResponse detail(@PathVariable UUID id) { return catalog.detail(id); }

    @GetMapping("/{id}/professionals")
    public List<PublicCatalogService.ProfessionalOption> professionals(@PathVariable UUID id) {
        return catalog.professionals(id);
    }
    @GetMapping("/{id}/availability")
    public List<PublicCatalogService.Slot> availability(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return catalog.availability(id, date);
    }

    // Cada foto tiene un id nuevo y nunca cambia: el navegador puede guardarla un año.
    @GetMapping("/{id}/images/{imageId}")
    public ResponseEntity<Resource> image(@PathVariable UUID id, @PathVariable UUID imageId) {
        var image = images.load(id, imageId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .contentType(MediaType.parseMediaType(image.contentType()))
                .contentLength(image.sizeBytes())
                .body(new FileSystemResource(image.path()));
    }
}
