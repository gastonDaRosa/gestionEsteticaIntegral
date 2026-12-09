package com.gestionesteticaintegral.repository;

import com.gestionesteticaintegral.domain.PaymentSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.util.Optional;

public interface PaymentSettingsRepository extends JpaRepository<PaymentSettings, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PaymentSettings s where s.id = 'MAIN'")
    Optional<PaymentSettings> lockCurrent();
}
