package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "account_invitations")
public class AccountInvitation {
    @Id public UUID id = UUID.randomUUID();
    @Column(nullable = false, unique = true) public String tokenHash;
    @Column(nullable = false) public UUID userId;
    @Column(nullable = false) public Instant expiresAt;
    public Instant usedAt;
    public boolean enableOnActivation;
    public String email;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public InvitationPurpose purpose;
    protected AccountInvitation() {}
    public AccountInvitation(UUID userId, String email, String hash, InvitationPurpose purpose, boolean enable) {
        this.userId = userId; this.email = email; tokenHash = hash;
        this.purpose = purpose;
        expiresAt = Instant.now().plus(purpose.validity());
        enableOnActivation = enable;
    }
}
