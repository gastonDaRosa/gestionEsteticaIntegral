package com.gestionesteticaintegral.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalBlock;

public interface ProfessionalBlockRepository extends JpaRepository<ProfessionalBlock, UUID> {
    @Query("select b from ProfessionalBlock b where b.professional = :professional "
            + "and b.startsAt < :end and b.endsAt > :start")
    List<ProfessionalBlock> overlapping(@Param("professional") Professional professional,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
