package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.User;

public interface ClientRepository extends JpaRepository<Client, UUID> {
    org.springframework.data.domain.Page<Client> findByFirstNameContainingIgnoreCase(String name, org.springframework.data.domain.Pageable pageable);

    Optional<Client> findByUser(User user);

    Optional<Client> findByUserId(UUID userId);

    /** Serializes autonomous requests and retries from the same client. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Client c where c.id = :clientId")
    Optional<Client> lockById(UUID clientId);
}
