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
    interface AgendaServiceFilter {
        UUID getId();
        String getName();
    }

    @Query("select distinct t.id as id, t.name as name from ProfessionalService ps join ps.treatmentService t "
            + "where (:professionalId is null or ps.professional.id = :professionalId) order by t.name, t.id")
    List<AgendaServiceFilter> findAgendaServices(UUID professionalId);

    @Query("select ps from ProfessionalService ps join fetch ps.professional p join fetch p.user "
            + "join fetch ps.treatmentService t where ps.enabled = true "
            + "and (:professionalId is null or p.id = :professionalId) "
            + "and (:serviceId is null or t.id = :serviceId)")
    List<ProfessionalService> findAgendaOfferings(UUID professionalId, UUID serviceId);

    @Query("select ps from ProfessionalService ps join fetch ps.professional p join fetch ps.treatmentService t "
            + "where ps.enabled = true and (:userId is null or p.user.id = :userId) order by t.name, p.name, ps.id")
    List<ProfessionalService> findForStaffRegistration(UUID userId);

    List<ProfessionalService> findByTreatmentServiceAndEnabledTrue(TreatmentService treatmentService);
    List<ProfessionalService> findByProfessional(Professional professional);
    Optional<ProfessionalService> findByProfessionalAndTreatmentService(
            Professional professional, TreatmentService treatmentService);
}
