package com.gestionesteticaintegral.repository;

import java.util.Collection;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.gestionesteticaintegral.domain.BookingStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.gestionesteticaintegral.domain.PaymentProof;
import com.gestionesteticaintegral.domain.PaymentProofStatus;

public interface PaymentProofRepository extends JpaRepository<PaymentProof, UUID> {
    @Query("select proof from PaymentProof proof join fetch proof.payment payment "
            + "join fetch payment.booking booking join fetch booking.client "
            + "where proof.reviewStatus = :status order by payment.createdAt")
    List<PaymentProof> findBookingProofsByStatus(PaymentProofStatus status);

    /**
     * Comprobantes, en cualquier estado de revisión, de las reservas de un profesional o de todas si
     * professionalId es null: el mismo alcance que el historial del personal. Del más antiguo al más nuevo.
     */
    @Query("select proof from PaymentProof proof join fetch proof.payment payment "
            + "join fetch payment.booking booking join booking.professionalService ps "
            + "where (:professionalId is null or ps.professional.id = :professionalId) "
            + "order by payment.createdAt, proof.id")
    List<PaymentProof> findBookingProofsForProfessional(UUID professionalId);

    /** Comprobantes de las reservas indicadas, del más antiguo al más nuevo. */
    @Query("select proof from PaymentProof proof join fetch proof.payment payment "
            + "join fetch payment.booking booking where booking.id in :bookingIds "
            + "order by payment.createdAt, proof.id")
    List<PaymentProof> findBookingProofsByBookingIds(Collection<UUID> bookingIds);

    /**
     * Historial administrativo: todos los comprobantes de reservas, filtrables por estado de revisión y de
     * reserva. Orden determinista del envío más reciente al más antiguo; el id desempata.
     */
    @Query(value = "select proof from PaymentProof proof join fetch proof.payment payment "
            + "join fetch payment.booking booking join fetch booking.client "
            + "join fetch booking.professionalService ps join fetch ps.professional join fetch ps.treatmentService "
            + "where (:reviewStatus is null or proof.reviewStatus = :reviewStatus) "
            + "and (:bookingStatus is null or booking.status = :bookingStatus) "
            + "order by payment.createdAt desc, proof.id desc",
            countQuery = "select count(proof) from PaymentProof proof join proof.payment payment "
            + "join payment.booking booking "
            + "where (:reviewStatus is null or proof.reviewStatus = :reviewStatus) "
            + "and (:bookingStatus is null or booking.status = :bookingStatus)")
    Page<PaymentProof> findForAdministration(PaymentProofStatus reviewStatus, BookingStatus bookingStatus,
            Pageable pageable);

    @Query("select proof from PaymentProof proof join fetch proof.payment payment "
            + "join fetch payment.booking booking where proof.id = :proofId")
    Optional<PaymentProof> findBookingProofById(UUID proofId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select proof from PaymentProof proof where proof.id = :proofId")
    Optional<PaymentProof> lockById(UUID proofId);
}
