package com.gestionesteticaintegral.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.MercadoPagoOrder;

import jakarta.persistence.LockModeType;

public interface MercadoPagoOrderRepository extends JpaRepository<MercadoPagoOrder, UUID> {
    Optional<MercadoPagoOrder> findFirstByBookingIdOrderByAttemptNumberDesc(UUID bookingId);

    java.util.List<MercadoPagoOrder> findAllByBookingIdOrderByAttemptNumberDesc(UUID bookingId);

    java.util.List<MercadoPagoOrder> findAllByBookingIdInOrderByAttemptNumberDesc(java.util.List<UUID> bookingIds);

    Optional<MercadoPagoOrder> findByExternalOrderId(String externalOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from MercadoPagoOrder o where o.externalOrderId = :externalOrderId")
    Optional<MercadoPagoOrder> lockByExternalOrderId(String externalOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from MercadoPagoOrder o where o.id = :id")
    Optional<MercadoPagoOrder> lockById(UUID id);
}
