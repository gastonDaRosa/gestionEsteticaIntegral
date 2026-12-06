package com.gestionesteticaintegral.identity.service;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.exception.EmailAlreadyRegisteredException;
import com.gestionesteticaintegral.identity.exception.PhoneAlreadyRegisteredException;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final AccessIdentityRepository accessIdentityRepository;

    @Transactional
    public User registerWithGoogle(String googleSubject, NewCustomerData customer) {
        User user = createCustomer(customer);
        user.markEmailVerified(Instant.now());   // GoogleAuthService ya exigió email_verified
        accessIdentityRepository.save(AccessIdentity.forGoogle(user, googleSubject));
        // TODO: guardar DataConsent con privacyPolicyVersion cuando exista la entidad
        // (Ley 18.331)
        return user;
    }

    @Transactional
    public User registerLocal(NewCustomerData customer, String passwordHash) {

        Optional<User> existingUser = userRepository.findByEmailAccess(customer.email());
        if (existingUser.isPresent()) {
            boolean usesGoogle = accessIdentityRepository.existsByUserAndProvider(existingUser.get(),
                    AuthProvider.GOOGLE);
            throw usesGoogle ? EmailAlreadyRegisteredException.withGoogle()
                    : EmailAlreadyRegisteredException.withPassword();
        }
        if (userRepository.existsByPhone(customer.phone())) {
            throw new PhoneAlreadyRegisteredException();
        }
        User user = createCustomer(customer);
        accessIdentityRepository.save(AccessIdentity.forLocal(user, customer.email(), passwordHash));
        return user;
    }

    private User createCustomer(NewCustomerData customer) {
        User user = userRepository.save(User.registerCustomer(customer.email(), customer.phone()));
        clientRepository.save(new Client(user, customer.firstName(), customer.lastName(), RegistrationSource.WEB));
        return user;
    }
}
