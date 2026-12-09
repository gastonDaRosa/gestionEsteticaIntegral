package com.gestionesteticaintegral.payments.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.payments.service.TransferProofAccessService;

import lombok.RequiredArgsConstructor;

/**
 * Consulta compartida de comprobantes: la clienta ve los de sus reservas, el colaborador los de
 * su profesional y ADMIN todos. Requiere sesión; no permite modificarlos.
 */
@RestController
@RequestMapping("/transfer-proofs")
@RequiredArgsConstructor
public class TransferProofController {
    private final TransferProofAccessService access;

    @GetMapping("/{proofId}/file")
    public ResponseEntity<byte[]> file(@AuthenticationPrincipal UUID userId, Authentication authentication,
            @PathVariable UUID proofId) {
        return access.file(userId, role(authentication), proofId).toResponse();
    }

    private static Role role(Authentication authentication) {
        var authorities = authentication.getAuthorities().stream().map(authority -> authority.getAuthority()).toList();
        if (authorities.contains("ROLE_ADMIN")) return Role.ADMIN;
        if (authorities.contains("ROLE_COLLABORATOR")) return Role.COLLABORATOR;
        return Role.CUSTOMER;
    }
}
