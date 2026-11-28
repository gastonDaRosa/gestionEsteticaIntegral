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
    @Query("select b from ProfessionalBlock b join fetch b.professional p "
            + "where (:professionalId is null or p.id = :professionalId) "
            + "and (:serviceId is null or exists (select ps.id from ProfessionalService ps "
            + "where ps.professional = p and ps.treatmentService.id = :serviceId)) "
            + "and b.startsAt < :end and b.endsAt > :start")
    List<ProfessionalBlock> findAgendaPeriod(UUID professionalId, UUID serviceId, LocalDateTime start, LocalDateTime end);

    @Query("select b from ProfessionalBlock b where b.professional = :professional "
            + "and b.startsAt < :end and b.endsAt > :start")
    List<ProfessionalBlock> overlapping(@Param("professional") Professional professional,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
