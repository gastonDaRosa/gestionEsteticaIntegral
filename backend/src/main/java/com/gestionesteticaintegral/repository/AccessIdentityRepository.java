package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.User;

public interface AccessIdentityRepository extends JpaRepository<AccessIdentity, UUID> {

    Optional<AccessIdentity> findByProviderAndProviderSubject(AuthProvider provider, String providerSubject);

    boolean existsByUserAndProvider(User user, AuthProvider provider);
}
