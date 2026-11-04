package com.gestionesteticaintegral.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.RecurringServiceAvailability;

public interface RecurringServiceAvailabilityRepository
        extends JpaRepository<RecurringServiceAvailability, UUID> {
    List<RecurringServiceAvailability> findByProfessionalServiceAndPublishedTrue(
            ProfessionalService offering);
    List<RecurringServiceAvailability> findByProfessionalService(ProfessionalService offering);

    @Query("select w from RecurringServiceAvailability w where w.professionalService = :offering "
            + "and w.published = true and w.weekday = :weekday and w.effectiveFrom <= :date "
            + "and (w.effectiveUntil is null or w.effectiveUntil >= :date)")
    List<RecurringServiceAvailability> publishedForOfferingOn(
            @Param("offering") ProfessionalService offering, @Param("weekday") int weekday,
            @Param("date") LocalDate date);

    @Query("select w from RecurringServiceAvailability w "
            + "where w.professionalService.professional = :professional "
            + "and w.published = true and w.exclusiveForProfessional = true "
            + "and w.weekday = :weekday and w.effectiveFrom <= :date "
            + "and (w.effectiveUntil is null or w.effectiveUntil >= :date)")
    List<RecurringServiceAvailability> exclusiveForProfessionalOn(
            @Param("professional") Professional professional, @Param("weekday") int weekday,
            @Param("date") LocalDate date);
}
