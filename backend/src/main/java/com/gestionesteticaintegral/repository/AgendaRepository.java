package com.gestionesteticaintegral.repository;

import com.gestionesteticaintegral.domain.AgendaConfiguration;

import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;

public interface AgendaRepository extends JpaRepository<AgendaConfiguration, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AgendaConfiguration a where a.id = 1")
    Optional<AgendaConfiguration> lockConfiguration();
}
