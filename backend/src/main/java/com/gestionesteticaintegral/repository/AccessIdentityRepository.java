package com.gestionesteticaintegral.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.User;

public interface AccessIdentityRepository extends JpaRepository<AccessIdentity, UUID> {

    Optional<AccessIdentity> findByProviderAndProviderSubject(AuthProvider provider, String providerSubject);

    boolean existsByUserAndProvider(User user, AuthProvider provider);

    /** Primer acceso creado para el usuario: su registro en el sitio. Null si nunca tuvo acceso. */
    @Query("select min(identity.createdAt) from AccessIdentity identity where identity.user.id = :userId")
    Instant firstCreatedAt(UUID userId);
}
