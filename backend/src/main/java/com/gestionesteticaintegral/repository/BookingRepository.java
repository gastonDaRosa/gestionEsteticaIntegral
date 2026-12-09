package com.gestionesteticaintegral.repository;

import java.time.LocalDateTime;
import java.util.Collection;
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
    @Query("select b from Booking b join fetch b.client join fetch b.professionalService ps "
            + "join fetch ps.professional join fetch ps.treatmentService "
            + "where (:professionalId is null or ps.professional.id = :professionalId) "
            + "and (:serviceId is null or ps.treatmentService.id = :serviceId) "
            + "and b.startsAt >= :start and b.startsAt < :end order by b.startsAt, b.id")
    List<Booking> findAgendaPeriod(UUID professionalId, UUID serviceId, LocalDateTime start, LocalDateTime end);

    @Query("select min(b.heldUntil) from Booking b where b.status in :statuses and b.heldUntil > :now "
            + "and (:professionalId is null or b.professionalService.professional.id = :professionalId) "
            + "and b.startsAt < :end and b.endsAt > :start")
    Optional<LocalDateTime> findNextAgendaHoldExpiry(UUID professionalId, LocalDateTime start, LocalDateTime end,
            LocalDateTime now, Collection<BookingStatus> statuses);

    @Query("select b from Booking b join fetch b.client join fetch b.professionalService ps "
            + "join fetch ps.professional join fetch ps.treatmentService "
            + "where b.id = :bookingId and (:professionalId is null or ps.professional.id = :professionalId)")
    Optional<Booking> findAgendaDetail(UUID bookingId, UUID professionalId);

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

    interface ClientHistoryCount {
        UUID getClientId();
        BookingStatus getStatus();
        long getTotal();
    }

    @Query("select b.client.id as clientId, b.status as status, count(b) as total from Booking b "
            + "where b.client.id in :clientIds and b.startsAt < :now "
            + "and b.status not in :pendingStatuses "
            + "and (:professionalId is null or b.professionalService.professional.id = :professionalId) "
            + "group by b.client.id, b.status")
    List<ClientHistoryCount> countClientHistory(Collection<UUID> clientIds, LocalDateTime now,
            Collection<BookingStatus> pendingStatuses, UUID professionalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :bookingId")
    Optional<Booking> lockById(UUID bookingId);

    @Query("select b.id from Booking b where b.status in :statuses and b.heldUntil <= :now")
    List<UUID> findExpiredHoldIds(LocalDateTime now, List<BookingStatus> statuses);
}
