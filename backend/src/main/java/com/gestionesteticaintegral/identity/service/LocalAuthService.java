package com.gestionesteticaintegral.identity.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.RegisterRequest;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LocalAuthService {
    private final RegistrationService registrationService;
    private final AuthSessionService authSessionService;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public AuthResponse register(RegisterRequest request) {

        NewCustomerData customer = new NewCustomerData(
                request.email(), request.phone(), request.firstName(), request.lastName(),
                request.privacyPolicyVersion());

        User user = registrationService.registerLocal(customer, passwordEncoder.encode(request.password()));

        return authSessionService.start(user, true);
    }
}
