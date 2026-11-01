package com.gestionesteticaintegral.identity.service;

import java.util.Locale;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.AuthResponse;
import com.gestionesteticaintegral.identity.dto.LoginRequest;
import com.gestionesteticaintegral.identity.dto.RegisterRequest;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LocalAuthService {
    private final RegistrationService registrationService;
    private final AuthSessionService authSessionService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;

    @Transactional
    public AuthResponse register(RegisterRequest request) {

        NewCustomerData customer = new NewCustomerData(
                request.email(), request.phone(), request.firstName(), request.lastName(),
                request.privacyPolicyVersion());

        User user = registrationService.registerLocal(customer, passwordEncoder.encode(request.password()));

        return authSessionService.start(user, true);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));

        User user = userRepository.findByEmailAccess(email).orElseThrow(() -> new IllegalStateException("User not found"));

        return authSessionService.start(user, false);
    }
}
