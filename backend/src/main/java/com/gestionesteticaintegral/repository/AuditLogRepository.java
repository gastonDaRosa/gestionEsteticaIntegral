package com.gestionesteticaintegral.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    List<AuditLog> findByEntityId(UUID entityId);

    @EntityGraph(attributePaths = "actorUser")
    List<AuditLog> findByEntityAndEntityIdInOrderByOccurredAtDescIdDesc(String entity, Collection<UUID> entityIds);
}
