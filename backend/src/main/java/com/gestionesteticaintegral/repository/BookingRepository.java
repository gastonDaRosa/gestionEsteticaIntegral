package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import com.gestionesteticaintegral.domain.Booking;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    @Query("select b from Booking b where b.client.id = :clientId and b.requestKey = :requestKey")
    Optional<Booking> findByClientAndRequestKey(UUID clientId, UUID requestKey);
}