package com.gestionesteticaintegral.repository;

import java.time.LocalDateTime;
import java.util.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.Pageable;
import com.gestionesteticaintegral.domain.OnlinePaymentNotice;

public interface OnlinePaymentNoticeRepository extends JpaRepository<OnlinePaymentNotice, UUID> {
    boolean existsByOrderIdAndEventType(UUID orderId, String eventType);
    @Query("select n.order.booking.id from OnlinePaymentNotice n where n.id = :id") Optional<UUID> findBookingId(UUID id);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select n from OnlinePaymentNotice n where n.id = :id") Optional<OnlinePaymentNotice> lockById(UUID id);
    @Query("select n.id from OnlinePaymentNotice n where n.completed = false and n.nextAttemptAt <= :now order by n.nextAttemptAt, n.id")
    List<UUID> due(LocalDateTime now, Pageable page);
    @Query("select n.id from OnlinePaymentNotice n where n.order.id = :orderId and n.completed = false") List<UUID> pendingForOrder(UUID orderId);
}
