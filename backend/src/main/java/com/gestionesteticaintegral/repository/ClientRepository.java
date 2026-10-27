package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.User;

public interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findByUser(User user);
}
