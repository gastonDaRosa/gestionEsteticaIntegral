package com.gestionesteticaintegral.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.ProfessionalService;
import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.TreatmentService;

public interface ProfessionalServiceRepository extends JpaRepository<ProfessionalService, UUID> {
    List<ProfessionalService> findByTreatmentServiceAndEnabledTrue(TreatmentService treatmentService);
    List<ProfessionalService> findByProfessional(Professional professional);
    Optional<ProfessionalService> findByProfessionalAndTreatmentService(
            Professional professional, TreatmentService treatmentService);
}
