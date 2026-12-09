package com.gestionesteticaintegral.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gestionesteticaintegral.domain.LoginAttempt;

import jakarta.persistence.LockModeType;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, String> {

    /**
     * SELECT ... FOR UPDATE: dos intentos simultáneos con el mismo email se
     * esperan entre sí, así ningún fallo se pierde al incrementar.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LoginAttempt a where a.email = :email")
    Optional<LoginAttempt> findForUpdate(@Param("email") String email);

    /** Un solo DELETE, sin leer antes la fila (se ejecuta en cada login correcto). */
    @Modifying
    @Query("delete from LoginAttempt a where a.email = :email")
    int deleteByEmail(@Param("email") String email);
}
