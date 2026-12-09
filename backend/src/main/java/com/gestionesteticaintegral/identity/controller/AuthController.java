package com.gestionesteticaintegral.identity.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.EmailVerificationRequest;
import com.gestionesteticaintegral.identity.dto.GoogleAuthRequest;
import com.gestionesteticaintegral.identity.dto.LoginRequest;
import com.gestionesteticaintegral.identity.dto.PasswordRecoveryRequest;
import com.gestionesteticaintegral.identity.dto.PasswordResetRequest;
import com.gestionesteticaintegral.identity.dto.RegisterRequest;
import com.gestionesteticaintegral.identity.service.EmailVerificationService;
import com.gestionesteticaintegral.identity.service.GoogleAuthService;
import com.gestionesteticaintegral.identity.service.LocalAuthService;
import com.gestionesteticaintegral.identity.service.PasswordRecoveryService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final GoogleAuthService googleAuthService;
    private final LocalAuthService localAuthService;
    private final PasswordRecoveryService passwordRecoveryService;
    private final EmailVerificationService emailVerificationService;
    @PostMapping("/google")
    public ResponseEntity<AuthResponse> authenticateWithGoogle(@Valid @RequestBody GoogleAuthRequest request) {
        AuthResponse response = googleAuthService.authenticate(request);
        HttpStatus status = response.newAccount() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(localAuthService.register(request));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return localAuthService.login(request);
    }

    @PostMapping("/password-recovery")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestPasswordRecovery(@Valid @RequestBody PasswordRecoveryRequest request) {
        passwordRecoveryService.request(request.email());
    }

    @PostMapping("/email-verification/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmailVerification(@Valid @RequestBody EmailVerificationRequest request) {
        emailVerificationService.confirm(request.token());
    }

    @PostMapping("/password-recovery/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmPasswordRecovery(@Valid @RequestBody PasswordResetRequest request) {
        passwordRecoveryService.confirm(request.token(), request.password());
    }
}
