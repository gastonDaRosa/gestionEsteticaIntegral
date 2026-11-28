package com.gestionesteticaintegral.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.TreatmentService;

public interface ProfessionalServiceRepository extends JpaRepository<ProfessionalService, UUID> {
    @Query("select ps from ProfessionalService ps join fetch ps.professional p join fetch ps.treatmentService t "
            + "where ps.enabled = true and (:userId is null or p.user.id = :userId) order by t.name, p.name, ps.id")
    List<ProfessionalService> findForStaffRegistration(UUID userId);

    List<ProfessionalService> findByTreatmentServiceAndEnabledTrue(TreatmentService treatmentService);
    List<ProfessionalService> findByProfessional(Professional professional);
    Optional<ProfessionalService> findByProfessionalAndTreatmentService(
            Professional professional, TreatmentService treatmentService);
}
