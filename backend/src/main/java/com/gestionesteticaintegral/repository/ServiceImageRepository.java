package com.gestionesteticaintegral.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.ServiceImage;

public interface ServiceImageRepository extends JpaRepository<ServiceImage, UUID> {
    List<ServiceImage> findByServiceIdOrderByPositionAsc(UUID serviceId);

    // Una sola consulta para todas las portadas y fotos de un listado de servicios.
    @Query("select i from ServiceImage i where i.service.id in :serviceIds order by i.position")
    List<ServiceImage> findForServices(Collection<UUID> serviceIds);

    Optional<ServiceImage> findByIdAndServiceId(UUID id, UUID serviceId);

    long countByServiceId(UUID serviceId);
}
