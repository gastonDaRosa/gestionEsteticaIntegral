package com.gestionesteticaintegral.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.ServiceAvailability;

public interface ServiceAvailabilityRepository extends JpaRepository<ServiceAvailability, UUID> {
    List<ServiceAvailability> findByProfessionalService(ProfessionalService offering);

    @Query("select w from ServiceAvailability w where w.professionalService = :offering "
            + "and w.published = true and w.startsAt < :end and w.endsAt > :start")
    List<ServiceAvailability> publishedForOffering(@Param("offering") ProfessionalService offering,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Query("select w from ServiceAvailability w where w.professionalService.professional = :professional "
            + "and w.published = true and w.exclusiveForProfessional = true "
            + "and w.startsAt < :end and w.endsAt > :start")
    List<ServiceAvailability> exclusiveForProfessional(@Param("professional") Professional professional,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
}
