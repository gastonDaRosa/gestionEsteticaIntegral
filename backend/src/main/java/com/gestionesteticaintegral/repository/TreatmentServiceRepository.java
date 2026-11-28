package com.gestionesteticaintegral.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.ServiceStatus;
import com.gestionesteticaintegral.domain.TreatmentService;

import jakarta.persistence.LockModeType;

public interface TreatmentServiceRepository extends JpaRepository<TreatmentService, UUID> {
    // Punto de integración para la consulta pública de la issue #14.
    List<TreatmentService> findByStatusOrderByNameAscIdAsc(ServiceStatus status);

    // Serializa los cambios de fotos de un mismo servicio (límite de 5 y orden).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TreatmentService s where s.id = :id")
    Optional<TreatmentService> findWithLockById(UUID id);
}
