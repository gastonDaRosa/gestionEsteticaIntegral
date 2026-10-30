package com.gestionesteticaintegral.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.gestionesteticaintegral.domain.TreatmentService;
import com.gestionesteticaintegral.domain.ServiceStatus;
import java.util.List;

public interface TreatmentServiceRepository extends JpaRepository<TreatmentService, UUID> {
    // Punto de integración para la consulta pública de la issue #14.
    List<TreatmentService> findByStatusOrderByNameAscIdAsc(ServiceStatus status);
}
