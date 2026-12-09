package com.gestionesteticaintegral.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.Professional;
import com.gestionesteticaintegral.domain.ProfessionalAvailability;

public interface ProfessionalAvailabilityRepository extends JpaRepository<ProfessionalAvailability, UUID> {
    List<ProfessionalAvailability> findByProfessionalAndEnabledTrue(Professional professional);
    List<ProfessionalAvailability> findByProfessional(Professional professional);
}
