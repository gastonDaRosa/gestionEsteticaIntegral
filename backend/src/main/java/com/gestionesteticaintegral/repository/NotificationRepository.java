package com.gestionesteticaintegral.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gestionesteticaintegral.domain.Notification;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    boolean existsByUserIdAndBookingIdAndEventType(UUID userId, UUID bookingId, String eventType);
}
