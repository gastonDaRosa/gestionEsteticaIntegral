package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailAccess(String emailAccess);

    Optional<User> findByPhone(String phone);

    boolean existsByPhone(String phone);
}
