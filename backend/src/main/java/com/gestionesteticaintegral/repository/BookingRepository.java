package com.gestionesteticaintegral.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;

import jakarta.persistence.LockModeType;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    @Query("select b from Booking b where b.client.id = :clientId and b.requestKey = :requestKey")
    Optional<Booking> findByClientAndRequestKey(UUID clientId, UUID requestKey);

    @Query("select b from Booking b join fetch b.professionalService ps "
            + "join fetch ps.professional join fetch ps.treatmentService "
            + "where b.client.user.id = :userId order by b.startsAt desc")
    List<Booking> findByOwner(UUID userId);

    @Query("select b from Booking b join fetch b.professionalService ps "
            + "join fetch ps.professional join fetch ps.treatmentService "
            + "where b.id = :bookingId and b.client.user.id = :userId")
    Optional<Booking> findOwnedById(UUID bookingId, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :bookingId and b.client.user.id = :userId")
    Optional<Booking> lockOwnedById(UUID bookingId, UUID userId);

    @Query("select b from Booking b join fetch b.client c join fetch b.professionalService ps "
            + "join fetch ps.professional join fetch ps.treatmentService "
            + "where b.status = :status and (:professionalId is null or ps.professional.id = :professionalId) "
            + "order by b.startsAt")
    List<Booking> findPendingForProfessional(BookingStatus status, UUID professionalId);

    @Query("select b from Booking b join fetch b.client join fetch b.professionalService ps "
            + "join fetch ps.professional join fetch ps.treatmentService "
            + "where ps.professional.id = :professionalId order by b.startsAt desc")
    List<Booking> findHistoryForProfessional(UUID professionalId);

    @Query("select b from Booking b join fetch b.client join fetch b.professionalService ps "
            + "join fetch ps.professional join fetch ps.treatmentService order by b.startsAt desc")
    List<Booking> findAllHistory();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :bookingId")
    Optional<Booking> lockById(UUID bookingId);

    // @Lock(LockModeType.PESSIMISTIC_WRITE)
    // @Query("select b from Booking b where b.status in :statuses and b.heldUntil <= :now")
    // List<Booking> lockExpiredHolds(LocalDateTime now, List<BookingStatus> statuses);

    @Query("select b.id from Booking b where b.status in :statuses and b.heldUntil <= :now")
    List<UUID> findExpiredHoldIds(LocalDateTime now, List<BookingStatus> statuses);
}
