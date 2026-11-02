package com.gestionesteticaintegral.catalog.agenda;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import com.gestionesteticaintegral.domain.Booking;
import com.gestionesteticaintegral.domain.BookingStatus;

public interface AgendaBookingRepository extends JpaRepository<Booking, UUID> {
    @Query("select b from Booking b join fetch b.professionalService ps join fetch ps.treatmentService "
            + "where b.endsAt > :start and b.startsAt < :end and b.status in :statuses")
    List<Booking> overlapping(LocalDateTime start, LocalDateTime end, List<BookingStatus> statuses);

    @Query("select b from Booking b join fetch b.professionalService ps join fetch ps.treatmentService "
            + "where ps.professional.id = :professionalId and b.endsAt > :start "
            + "and b.startsAt < :end and b.status in :statuses")
    List<Booking> overlappingForProfessional(UUID professionalId, LocalDateTime start,
            LocalDateTime end, List<BookingStatus> statuses);
}