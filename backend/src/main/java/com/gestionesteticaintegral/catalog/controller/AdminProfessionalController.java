package com.gestionesteticaintegral.catalog.controller;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.catalog.service.ProfessionalConfigurationService;
import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Role;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/professionals")
@RequiredArgsConstructor
public class AdminProfessionalController {
    private final ProfessionalConfigurationService configuration;

    public record CreateProfessional(@NotNull UUID userId, @NotBlank @Size(max = 150) String name) { }
    public record AssignService(@NotNull UUID serviceId, AvailabilityMode availabilityMode) { }
    public record ChangeAvailabilityMode(@NotNull AvailabilityMode availabilityMode) { }
    public record AddWeeklySlot(@Min(1) @Max(7) int weekday,
            @NotNull LocalTime startTime, @NotNull LocalTime endTime,
            @NotNull LocalDate effectiveFrom, LocalDate effectiveUntil) { }
    public record ServiceRecurringWindow(@Min(1) @Max(7) int weekday,
            @Min(1) @Max(5) Integer weekOfMonth,
            @NotNull LocalTime startTime, @NotNull LocalTime endTime,
            @NotNull LocalDate effectiveFrom, LocalDate effectiveUntil) { }
    public record AddDatedWindow(@NotNull LocalDateTime startsAt,
            @NotNull LocalDateTime endsAt) { }
    public record SetPublished(@NotNull Boolean published) { }
    public record SetEnabled(@NotNull Boolean enabled) { }

    private static Role role(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"))
                ? Role.ADMIN : Role.COLLABORATOR;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public List<ProfessionalConfigurationService.ProfessionalView> list(
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.listFor(userId, role(authentication));
    }

    @GetMapping("/eligible-users")
    @PreAuthorize("hasRole('ADMIN')")
    public List<ProfessionalConfigurationService.StaffAccount> eligibleStaff() {
        return configuration.eligibleStaff();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProfessionalConfigurationService.ProfessionalView> create(
            @Valid @RequestBody CreateProfessional request) {
        var result = configuration.create(request.userId(), request.name());
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + result.id()))
                .body(result);
    }

    @PostMapping("/{id}/services")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProfessionalConfigurationService.Offering> assignService(
            @PathVariable UUID id, @Valid @RequestBody AssignService request) {
        var result = configuration.assignService(id, request.serviceId(), request.availabilityMode());
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + id
                + "/services/" + result.id())).body(result);
    }

    @PutMapping("/{id}/services/{offeringId}/availability-mode")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ProfessionalConfigurationService.Offering changeAvailabilityMode(
            @PathVariable UUID id, @PathVariable UUID offeringId,
            @Valid @RequestBody ChangeAvailabilityMode request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.changeAvailabilityMode(id, offeringId, request.availabilityMode(),
                userId, role(authentication));
    }

    @DeleteMapping("/{id}/services/{offeringId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProfessionalConfigurationService.Offering removeService(
            @PathVariable UUID id, @PathVariable UUID offeringId) {
        return configuration.removeService(id, offeringId);
    }

    @PostMapping("/{id}/services/{offeringId}/weekly-windows")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ResponseEntity<ProfessionalConfigurationService.ServiceWeeklyWindow> addServiceWeeklyWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId,
            @Valid @RequestBody ServiceRecurringWindow request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        var result = configuration.addServiceWeeklyWindow(id, offeringId, request.weekday(), request.weekOfMonth(),
                request.startTime(), request.endTime(), request.effectiveFrom(), request.effectiveUntil(),
                userId, role(authentication));
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + id
                + "/services/" + offeringId + "/weekly-windows/" + result.id())).body(result);
    }

    @PutMapping("/{id}/services/{offeringId}/weekly-windows/{windowId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ProfessionalConfigurationService.ServiceWeeklyWindow updateServiceWeeklyWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId, @PathVariable UUID windowId,
            @Valid @RequestBody ServiceRecurringWindow request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.updateServiceWeeklyWindow(id, offeringId, windowId, request.weekday(), request.weekOfMonth(),
                request.startTime(), request.endTime(), request.effectiveFrom(), request.effectiveUntil(),
                userId, role(authentication));
    }

    @PatchMapping("/{id}/services/{offeringId}/weekly-windows/{windowId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ProfessionalConfigurationService.ServiceWeeklyWindow publishServiceWeeklyWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId, @PathVariable UUID windowId,
            @Valid @RequestBody SetPublished request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.setServiceWeeklyWindowPublished(id, offeringId, windowId,
                request.published(), userId, role(authentication));
    }

    @DeleteMapping("/{id}/services/{offeringId}/weekly-windows/{windowId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ResponseEntity<Void> deleteServiceWeeklyWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId, @PathVariable UUID windowId,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        configuration.deleteServiceWeeklyWindow(id, offeringId, windowId, userId, role(authentication));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/services/{offeringId}/dated-windows")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ResponseEntity<ProfessionalConfigurationService.ServiceDatedWindow> addDatedWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId,
            @Valid @RequestBody AddDatedWindow request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        var result = configuration.addDatedWindow(id, offeringId, request.startsAt(),
                request.endsAt(), userId, role(authentication));
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + id
                + "/services/" + offeringId + "/dated-windows/" + result.id())).body(result);
    }

    @PutMapping("/{id}/services/{offeringId}/dated-windows/{windowId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ProfessionalConfigurationService.ServiceDatedWindow updateDatedWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId, @PathVariable UUID windowId,
            @Valid @RequestBody AddDatedWindow request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.updateDatedWindow(id, offeringId, windowId, request.startsAt(),
                request.endsAt(), userId, role(authentication));
    }

    @PatchMapping("/{id}/services/{offeringId}/dated-windows/{windowId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ProfessionalConfigurationService.ServiceDatedWindow publishDatedWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId, @PathVariable UUID windowId,
            @Valid @RequestBody SetPublished request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.setDatedWindowPublished(id, offeringId, windowId,
                request.published(), userId, role(authentication));
    }

    @DeleteMapping("/{id}/services/{offeringId}/dated-windows/{windowId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ResponseEntity<Void> deleteDatedWindow(
            @PathVariable UUID id, @PathVariable UUID offeringId, @PathVariable UUID windowId,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        configuration.deleteDatedWindow(id, offeringId, windowId, userId, role(authentication));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/weekly-slots")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ResponseEntity<ProfessionalConfigurationService.WeeklySlot> addWeeklySlot(
            @PathVariable UUID id, @Valid @RequestBody AddWeeklySlot request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        var result = configuration.addWeeklySlot(id, request.weekday(), request.startTime(),
                request.endTime(), request.effectiveFrom(), request.effectiveUntil(),
                userId, role(authentication));
        return ResponseEntity.created(URI.create("/api/v1/admin/professionals/" + id
                + "/weekly-slots/" + result.id())).body(result);
    }

    @PutMapping("/{id}/weekly-slots/{slotId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ProfessionalConfigurationService.WeeklySlot updateWeeklySlot(
            @PathVariable UUID id, @PathVariable UUID slotId,
            @Valid @RequestBody AddWeeklySlot request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.updateWeeklySlot(id, slotId, request.weekday(), request.startTime(),
                request.endTime(), request.effectiveFrom(), request.effectiveUntil(),
                userId, role(authentication));
    }

    @PatchMapping("/{id}/weekly-slots/{slotId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ProfessionalConfigurationService.WeeklySlot setWeeklySlotEnabled(
            @PathVariable UUID id, @PathVariable UUID slotId,
            @Valid @RequestBody SetEnabled request,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        return configuration.setWeeklySlotEnabled(id, slotId, request.enabled(),
                userId, role(authentication));
    }

    @DeleteMapping("/{id}/weekly-slots/{slotId}")
    @PreAuthorize("hasAnyRole('ADMIN','COLLABORATOR')")
    public ResponseEntity<Void> deleteWeeklySlot(
            @PathVariable UUID id, @PathVariable UUID slotId,
            @AuthenticationPrincipal UUID userId, Authentication authentication) {
        configuration.deleteWeeklySlot(id, slotId, userId, role(authentication));
        return ResponseEntity.noContent().build();
    }
}
