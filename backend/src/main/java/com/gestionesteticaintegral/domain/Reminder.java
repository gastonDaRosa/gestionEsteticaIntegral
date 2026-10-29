package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Scheduled follow-up for a client. Read is set on a confirmed read event. */
@Entity
@Table(name = "reminders")
public class Reminder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_reminders_client"))
    private Client client;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Column(name = "read", nullable = false)
    private boolean read;

    protected Reminder() {
        // Required by JPA.
    }

    public Reminder(Client client, Instant scheduledAt) {
        this.client = Objects.requireNonNull(client, "Client is required");
        this.scheduledAt = Objects.requireNonNull(scheduledAt, "Scheduled time is required");
        this.read = false;
    }

    public void reschedule(Instant scheduledAt) {
        if (read) {
            throw new IllegalStateException("A read reminder cannot be rescheduled");
        }
        this.scheduledAt = Objects.requireNonNull(scheduledAt, "Scheduled time is required");
    }

    public void markRead() {
        this.read = true;
    }

    public UUID getId() { return id; }
    public Client getClient() { return client; }
    public Instant getScheduledAt() { return scheduledAt; }
    public boolean isRead() { return read; }
}
