package com.gestionesteticaintegral.identity.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.identity.dto.ProfileResponse;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProfileService {
    private final UserRepository userRepository;
    private final ClientRepository clientRepository;

    @Transactional(readOnly = true)
    public ProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Authenticated user not found"));
        Client client = clientRepository.findByUser(user).orElse(null);
        return ProfileResponse.from(user, client);
    }
}
