package com.gestionesteticaintegral.clients.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ClientProfileService {
    private final ClientRepository clients;

    @Transactional(readOnly = true)
    public UUID requireClientId(UUID userId) {
        return clients.findByUserId(userId)
                .orElseThrow(() -> new BusinessRuleException("CLIENT_PROFILE_REQUIRED",
                        "La cuenta no tiene una ficha de cliente para solicitar reservas"))
                .getId();
    }
}
