package com.gestionesteticaintegral.identity.controller;

import java.util.*;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.domain.User.Permission;
import com.gestionesteticaintegral.identity.service.AdminUsersService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.data.domain.Page;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class AdminUsersController {
    private final AdminUsersService service;
    @ExceptionHandler(org.springframework.mail.MailException.class)
    public org.springframework.http.ProblemDetail mailFailure(org.springframework.mail.MailException exception) {
        // Mail exceptions can contain the message body, including the one-use link.
        org.slf4j.LoggerFactory.getLogger(getClass()).error("No fue posible enviar la invitación ({})", exception.getClass().getSimpleName());
        return org.springframework.http.ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                "No fue posible enviar el correo de verificación. No se guardaron cambios; intentá nuevamente.");
    }
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public org.springframework.http.ProblemDetail duplicate(org.springframework.dao.DataIntegrityViolationException exception) {
        return org.springframework.http.ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatus.CONFLICT,
                "Los datos entran en conflicto con un registro existente. Revisá el correo y el teléfono.");
    }
    public record Edit(@NotBlank @Size(max=100) String name,
            @NotBlank @Email @Size(max=254) String email,
            @Pattern(regexp="^\\+?[0-9]{8,15}$") String phone,
            @NotNull Role role, @NotNull Set<@NotNull Permission> permissions,
            UUID clientId, @Size(max=500) String verification, @Size(max=20) String identityDocument) {
        @AssertTrue(message="Solo Colaborador puede tener permisos configurables")
        public boolean isPermissionsValid() { return permissions == null || permissions.isEmpty() || role == Role.COLLABORATOR; }
    }
    public record Status(@NotNull Boolean enabled) {}
    public record EmailChange(@NotBlank @Email @Size(max=254) String email) {}
    public record Activation(@NotBlank @Size(max=100) String token,
            @NotBlank @Size(min=8,max=72) @com.gestionesteticaintegral.shared.validation.NotCommonPassword String password) {
        @Override public String toString() { return "Activation[credentials=REDACTED]"; }
    }

    @GetMapping("/admin/users") @PreAuthorize("hasRole('ADMIN')")
    public Page<AdminUsersService.Account> list(@RequestParam(required=false) Role role, @RequestParam(defaultValue="0") int page) { return service.list(role,page); }
    @GetMapping("/admin/users/{id}") @PreAuthorize("hasRole('ADMIN')")
    public AdminUsersService.Account get(@PathVariable UUID id) { return service.get(id); }
    @GetMapping("/admin/users/client-candidates") @PreAuthorize("hasRole('ADMIN')")
    public Page<AdminUsersService.Candidate> candidates(@RequestParam(defaultValue="") String name, @RequestParam(defaultValue="0") int page) { return service.candidates(name,page); }
    @PostMapping("/admin/users/{id}/email-change") @PreAuthorize("hasRole('ADMIN')") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void email(@AuthenticationPrincipal UUID actor,@PathVariable UUID id,@Valid @RequestBody EmailChange request) { service.changeEmail(actor,id,request.email()); }
    @PostMapping("/admin/users") @PreAuthorize("hasRole('ADMIN')")
    public AdminUsersService.Account create(@AuthenticationPrincipal UUID actor, @Valid @RequestBody Edit request) { return service.create(actor,request); }
    @PutMapping("/admin/users/{id}") @PreAuthorize("hasRole('ADMIN')")
    public AdminUsersService.Account update(@AuthenticationPrincipal UUID actor,@PathVariable UUID id,@Valid @RequestBody Edit request) { return service.update(actor,id,request); }
    @PatchMapping("/admin/users/{id}/status") @PreAuthorize("hasRole('ADMIN')")
    public AdminUsersService.Account status(@AuthenticationPrincipal UUID actor,@PathVariable UUID id,@Valid @RequestBody Status request) { return service.status(actor,id,request.enabled()); }
    @PostMapping("/admin/users/{id}/invitation") @PreAuthorize("hasRole('ADMIN')") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void resend(@AuthenticationPrincipal UUID actor,@PathVariable UUID id) { service.resend(actor,id); }
    @PostMapping("/auth/activate") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void activate(@Valid @RequestBody Activation request) { service.activate(request); }
}
