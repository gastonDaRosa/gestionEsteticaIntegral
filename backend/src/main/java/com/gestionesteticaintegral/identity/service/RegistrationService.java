package com.gestionesteticaintegral.identity.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.User;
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
    public User registerWithGoogle(String googleSubject, String email, String firstName, String lastName,
            String privacyPolicyVersion) {
        User user = userRepository.save(User.registerCustomer(email, null));
        clientRepository.save(new Client(user, firstName, lastName, RegistrationSource.WEB));
        accessIdentityRepository.save(AccessIdentity.forGoogle(user, googleSubject));
        // TODO: guardar DataConsent con privacyPolicyVersion cuando exista la entidad
        // (Ley 18.331)
        return user;
    }
}
