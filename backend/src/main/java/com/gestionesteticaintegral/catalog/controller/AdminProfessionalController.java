package com.gestionesteticaintegral.catalog.controller;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.catalog.service.ProfessionalConfigurationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/professionals")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminProfessionalController {
    private final ProfessionalConfigurationService configuration;

    public record CreateProfessional(@NotNull UUID userId, @NotBlank @Size(max = 150) String name) { }
    public record AssignService(@NotNull UUID serviceId) { }
    public record AddWeeklySlot(@Min(1) @Max(7) int weekday,
            @NotNull LocalTime startTime, @NotNull LocalTime endTime,
            @NotNull LocalDate effectiveFrom, LocalDate effectiveUntil) { }

    @GetMapping
    public List<ProfessionalConfigurationService.ProfessionalView> list() {
        return configuration.list();
    }

    @GetMapping("/eligible-users")
    public List<ProfessionalConfigurationService.StaffAccount> eligibleStaff() {
        return configuration.eligibleStaff();
    }

    @PostMapping
    public ResponseEntity<ProfessionalConfigurationService.ProfessionalView> create(
            @Valid @RequestBody CreateProfessional request) {
        var result = configuration.create(request.userId(), request.name());
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + result.id()))
                .body(result);
    }

    @PostMapping("/{id}/services")
    public ResponseEntity<ProfessionalConfigurationService.Offering> assignService(
            @PathVariable UUID id, @Valid @RequestBody AssignService request) {
        var result = configuration.assignService(id, request.serviceId());
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + id
                + "/services/" + result.id())).body(result);
    }

    @PostMapping("/{id}/weekly-slots")
    public ResponseEntity<ProfessionalConfigurationService.WeeklySlot> addWeeklySlot(
            @PathVariable UUID id, @Valid @RequestBody AddWeeklySlot request) {
        var result = configuration.addWeeklySlot(id, request.weekday(), request.startTime(),
                request.endTime(), request.effectiveFrom(), request.effectiveUntil());
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + id
                + "/weekly-slots/" + result.id())).body(result);
    }
}
