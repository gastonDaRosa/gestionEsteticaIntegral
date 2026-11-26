package com.gestionesteticaintegral.repository;

import java.time.LocalDateTime;
import java.util.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.Pageable;
import com.gestionesteticaintegral.domain.OnlinePaymentContinuation;

public interface OnlinePaymentContinuationRepository extends JpaRepository<OnlinePaymentContinuation, UUID> {
    Optional<OnlinePaymentContinuation> findByOrderId(UUID orderId);
    Optional<OnlinePaymentContinuation> findByOrderBookingId(UUID bookingId);
    java.util.List<OnlinePaymentContinuation> findByOrderBookingIdIn(java.util.List<UUID> bookingIds);
    @Query("select w from OnlinePaymentContinuation w where w.status <> :status "
            + "and w.order.booking.status <> com.gestionesteticaintegral.domain.BookingStatus.CANCELLED_BY_BUSINESS")
    org.springframework.data.domain.Page<OnlinePaymentContinuation> findForConfirmationReview(
            com.gestionesteticaintegral.domain.PaymentContinuationStatus status, Pageable page);
    @Query("select w.id from OnlinePaymentContinuation w where w.order.id = :orderId") Optional<UUID> findIdForOrder(UUID orderId);
    @Query("select w.order.booking.id from OnlinePaymentContinuation w where w.id = :id") Optional<UUID> findBookingId(UUID id);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select w from OnlinePaymentContinuation w where w.id = :id")
    Optional<OnlinePaymentContinuation> lockById(UUID id);
    @Query("select w.id from OnlinePaymentContinuation w where w.status = com.gestionesteticaintegral.domain.PaymentContinuationStatus.PENDING and w.nextAttemptAt <= :now order by w.nextAttemptAt, w.id")
    List<UUID> due(LocalDateTime now, Pageable page);
}
