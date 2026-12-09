package com.gestionesteticaintegral.identity.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

import com.gestionesteticaintegral.domain.AccountInvitation;
import com.gestionesteticaintegral.domain.InvitationPurpose;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.AccountInvitationRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InvitationTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AccountInvitationRepository invitations;

    public String issue(User u, String email, InvitationPurpose purpose, boolean enable){
        invitations.findByUserIdAndUsedAtIsNull(u.getId()).forEach(i -> i.usedAt = Instant.now());
        byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var invitation = new AccountInvitation(u.getId(), email, hash(token), purpose, enable);
        invitations.save(invitation);
        return token;
    }

    static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
