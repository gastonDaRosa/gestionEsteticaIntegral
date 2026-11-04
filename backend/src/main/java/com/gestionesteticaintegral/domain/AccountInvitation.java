package com.gestionesteticaintegral.domain;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.*;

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
    public boolean emailChange;
    protected AccountInvitation() {}
    public AccountInvitation(UUID userId, String email, String hash, boolean enable) {
        this.userId = userId; this.email = email; tokenHash = hash;
        expiresAt = Instant.now().plusSeconds(86400); enableOnActivation = enable;
    }
}
