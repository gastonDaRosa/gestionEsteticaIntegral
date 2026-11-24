package com.gestionesteticaintegral.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.AvailabilityMode;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;

public interface AgendaBookingRepository extends JpaRepository<Booking, UUID> {
    @Query("select b from Booking b join fetch b.professionalService ps join fetch ps.treatmentService "
            + "where b.endsAt > :start and b.startsAt < :end and b.status in :statuses")
    List<Booking> overlapping(LocalDateTime start, LocalDateTime end, List<BookingStatus> statuses);

    @Query("select b from Booking b join fetch b.professionalService ps join fetch ps.treatmentService "
            + "where ps.professional.id = :professionalId and b.endsAt > :start "
            + "and b.startsAt < :end and b.status in :statuses "
            + "and (b.heldUntil is null or b.heldUntil > :now)")
    List<Booking> overlappingForProfessional(UUID professionalId, LocalDateTime start,
            LocalDateTime end, List<BookingStatus> statuses, LocalDateTime now);

    @Query("select count(b) > 0 from Booking b where b.professionalService.id = :offeringId "
            + "and b.startsAt >= :now and b.status in :statuses")
    boolean hasActiveFutureForOffering(UUID offeringId, LocalDateTime now,
            List<BookingStatus> statuses);

    @Query("select count(b) > 0 from Booking b where b.professionalService.treatmentService.id = :serviceId "
            + "and b.startsAt >= :now and b.status in :statuses")
    boolean hasActiveFutureForService(UUID serviceId, LocalDateTime now, List<BookingStatus> statuses);

    @Query("select count(b) > 0 from Booking b where b.professionalService.professional.id = :professionalId "
            + "and b.professionalService.availabilityMode = :mode "
            + "and b.startsAt >= :now and b.status in :statuses")
    boolean hasActiveFutureForProfessionalMode(UUID professionalId, AvailabilityMode mode,
            LocalDateTime now, List<BookingStatus> statuses);
}
