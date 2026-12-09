package com.gestionesteticaintegral.repository;

import java.util.*;
import com.gestionesteticaintegral.domain.AccountInvitation;
import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;

public interface AccountInvitationRepository extends JpaRepository<AccountInvitation, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccountInvitation> findByTokenHash(String hash);
    List<AccountInvitation> findByUserIdAndUsedAtIsNull(UUID userId);
}
