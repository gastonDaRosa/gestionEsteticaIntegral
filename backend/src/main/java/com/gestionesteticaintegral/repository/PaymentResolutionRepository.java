package com.gestionesteticaintegral.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.PaymentResolution;

public interface PaymentResolutionRepository extends JpaRepository<PaymentResolution, UUID> { }
