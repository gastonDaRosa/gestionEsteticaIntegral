package com.gestionesteticaintegral.repository;

import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.gestionesteticaintegral.domain.BookingStatus;
import com.gestionesteticaintegral.domain.PaymentStatus;
import com.gestionesteticaintegral.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    @Query("select p from Payment p join fetch p.booking b join fetch b.client "
            + "join fetch b.professionalService ps join fetch ps.treatmentService join fetch ps.professional "
            + "where b.status = :bookingStatus and p.status in :paymentStatuses order by p.createdAt")
    List<Payment> findForCancellationRefunds(BookingStatus bookingStatus, List<PaymentStatus> paymentStatuses);

    boolean existsByBookingId(UUID bookingId);
    List<Payment> findByBookingIdIn(List<UUID> bookingIds);
    List<Payment> findByBookingIdOrderByCreatedAtDesc(UUID bookingId);
}
