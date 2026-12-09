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

/** Immutable record of a domain change; actor may be null for system events. */
@Entity
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", updatable = false,
            foreignKey = @ForeignKey(name = "fk_audit_logs_actor"))
    private User actorUser;

    @Column(name = "entity", nullable = false, updatable = false, length = 100)
    private String entity;

    @Column(name = "entity_id", nullable = false, updatable = false)
    private UUID entityId;

    @Column(name = "previous_state", updatable = false, columnDefinition = "text")
    private String previousState;

    @Column(name = "new_state", updatable = false, columnDefinition = "text")
    private String newState;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AuditLog() {
        // Required by JPA.
    }

    public AuditLog(User actorUser, String entity, UUID entityId,
            String previousState, String newState, Instant occurredAt) {
        if (entity == null || entity.isBlank() || entity.trim().length() > 100) {
            throw new IllegalArgumentException("Entity name is required and must fit in 100 characters");
        }
        if (previousState == null && newState == null) {
            throw new IllegalArgumentException("At least one state is required");
        }
        this.actorUser = actorUser;
        this.entity = entity.trim();
        this.entityId = Objects.requireNonNull(entityId, "Entity ID is required");
        this.previousState = previousState;
        this.newState = newState;
        this.occurredAt = Objects.requireNonNull(occurredAt, "Occurrence time is required");
    }

    public UUID getId() { return id; }
    public User getActorUser() { return actorUser; }
    public String getEntity() { return entity; }
    public UUID getEntityId() { return entityId; }
    public String getPreviousState() { return previousState; }
    public String getNewState() { return newState; }
    public Instant getOccurredAt() { return occurredAt; }
}
