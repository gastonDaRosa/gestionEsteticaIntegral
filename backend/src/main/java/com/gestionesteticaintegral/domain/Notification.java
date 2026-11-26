package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.Check;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** WhatsApp notice addressed to exactly one client or staff user. */
@Entity
@Table(name = "notifications")
@Check(constraints = "(client_id IS NULL) <> (user_id IS NULL)")
public class Notification {

    private static final String WHATSAPP = "WHATSAPP";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id", updatable = false,
            foreignKey = @ForeignKey(name = "fk_notifications_client"))
    private Client client;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", updatable = false,
            foreignKey = @ForeignKey(name = "fk_notifications_user"))
    private User user;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "channel", nullable = false, updatable = false, length = 20)
    private String channel;

    @Column(name = "read", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "destination_phone", length = 32)
    private String destinationPhone;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", foreignKey = @ForeignKey(name = "fk_notifications_booking"))
    private Booking booking;

    protected Notification() {
        // Required by JPA.
    }

    private Notification(Client client, User user, String eventType,
            String destinationPhone, Booking booking, Instant createdAt) {
        this.client = client;
        this.user = user;
        this.eventType = requireText(eventType, "Event type", 100);
        this.destinationPhone = "BOOKING_CANCELLED_BY_BUSINESS".equals(eventType) && destinationPhone == null
                ? null : requireText(destinationPhone, "Destination phone", 32);
        this.booking = booking;
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required");
        this.channel = WHATSAPP;
        this.read = false;
        validateRecipient();
    }

    public static Notification forClient(Client client, String eventType,
            String destinationPhone, Booking booking, Instant createdAt) {
        return new Notification(Objects.requireNonNull(client, "Client is required"), null,
                eventType, destinationPhone, booking, createdAt);
    }

    public static Notification forUser(User user, String eventType,
            String destinationPhone, Booking booking, Instant createdAt) {
        return new Notification(null, Objects.requireNonNull(user, "User is required"),
                eventType, destinationPhone, booking, createdAt);
    }

    public void markRead() {
        this.read = true;
    }

    @PrePersist
    @PreUpdate
    private void validateRecipient() {
        if ((client == null) == (user == null)) {
            throw new IllegalStateException("A notification requires exactly one recipient");
        }
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException(field + " is required and must fit in " + maxLength + " characters");
        }
        return value.trim();
    }

    public UUID getId() { return id; }
    public Client getClient() { return client; }
    public User getUser() { return user; }
    public String getEventType() { return eventType; }
    public String getChannel() { return channel; }
    public boolean isRead() { return read; }
    public Instant getCreatedAt() { return createdAt; }
    public String getDestinationPhone() { return destinationPhone; }
    public Booking getBooking() { return booking; }
}
