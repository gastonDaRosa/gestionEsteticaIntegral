package com.gestionesteticaintegral.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.gestionesteticaintegral.domain.BankTransferSettings;

public interface BankTransferSettingsRepository extends JpaRepository<BankTransferSettings, String> { }
