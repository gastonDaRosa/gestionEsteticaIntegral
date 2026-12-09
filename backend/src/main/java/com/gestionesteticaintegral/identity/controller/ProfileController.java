package com.gestionesteticaintegral.identity.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.identity.dto.ProfileResponse;
import com.gestionesteticaintegral.identity.service.EmailVerificationService;
import com.gestionesteticaintegral.identity.service.ProfileService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/users/me")
@RequiredArgsConstructor
public class ProfileController {
    private final ProfileService profileService;
    private final EmailVerificationService emailVerificationService;

    @GetMapping
    public ProfileResponse getProfile(@AuthenticationPrincipal UUID userId) {

        return profileService.getProfile(userId);
    }

    /** Reenvía el enlace de verificación del correo. Siempre 202, aunque no haga falta enviarlo. */
    @PostMapping("/email-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resendEmailVerification(@AuthenticationPrincipal UUID userId) {
        emailVerificationService.resend(userId);
    }
}
