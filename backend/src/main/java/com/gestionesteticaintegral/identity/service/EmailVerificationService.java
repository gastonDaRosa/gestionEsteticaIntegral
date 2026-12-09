package com.gestionesteticaintegral.identity.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AccountInvitation;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.InvitationPurpose;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.AccountInvitationRepository;
import com.gestionesteticaintegral.repository.AuditLogRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Verificación del correo de quien se registra con contraseña (CU04).
 * No bloquea el ingreso: la cuenta funciona y el sitio muestra un aviso hasta que se verifique.
 * Reutiliza los tokens de account_invitations (SHA-256, un solo uso) con el propósito EMAIL_VERIFICATION.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
    private static final String SUBJECT = "Confirmá tu correo en Estética & Salud";

    private final UserRepository users;
    private final AccountInvitationRepository invitations;
    private final InvitationTokenService tokens;
    private final AuditLogRepository auditLogs;
    private final JavaMailSender mailSender;
    @Value("${app.activation.from:no-reply@localhost}") private String from;
    @Value("${app.email-verification.base-url:http://localhost:5173/verificar-correo}") private String verificationUrl;

    /** Al registrarse. Si el mail falla, la cuenta igual se crea: después se puede reenviar. */
    @Transactional
    public void sendFor(User u) {
        if (u.getEmailAccess() == null || u.isEmailVerified()) return;
        String token = tokens.issue(u, u.getEmailAccess(), InvitationPurpose.EMAIL_VERIFICATION, false);
        send(u.getEmailAccess(),
                "Hola:\n\n"
                + "Gracias por registrarte en Estética & Salud.\n"
                + "Confirmá que este es tu correo desde este enlace, válido por 24 horas y de un solo uso:\n\n"
                + verificationUrl + "#token=" + token + "\n\n"
                + "Así podemos avisarte de tus turnos y ayudarte si olvidás tu contraseña.\n"
                + "Si no creaste una cuenta, ignorá este mensaje.\n\n"
                + "Estética & Salud");
    }

    /** Reenvío pedido desde el aviso del sitio. Sin efecto si ya está verificado o se pidió hace menos de 1 minuto. */
    @Transactional
    public void resend(UUID userId) {
        User u = users.findById(userId).orElse(null);
        if (u == null || u.getStatus() != UserStatus.ACTIVE || requestedRecently(u)) return;
        sendFor(u);
    }

    @Transactional
    public void confirm(String token) {
        // findByTokenHash bloquea la fila: dos confirmaciones simultáneas no pueden usar el mismo token
        AccountInvitation invitation = invitations.findByTokenHash(InvitationTokenService.hash(token))
                .orElseThrow(EmailVerificationService::invalid);
        if (invitation.purpose != InvitationPurpose.EMAIL_VERIFICATION
                || invitation.usedAt != null
                || !invitation.expiresAt.isAfter(Instant.now())) throw invalid();

        User u = users.findById(invitation.userId).orElseThrow(EmailVerificationService::invalid);
        // Si el correo cambió después de mandar el enlace, ese enlace ya no prueba nada
        if (!invitation.email.equals(u.getEmailAccess())) throw invalid();

        Instant now = Instant.now();
        invitation.usedAt = now;
        u.markEmailVerified(now);
        auditLogs.save(new AuditLog(u, "User:VERIFY_EMAIL", u.getId(), null, "EMAIL_VERIFIED", now));
    }

    /** Un EMAIL_VERIFICATION pendiente cuyo vencimiento está a más de (24 h - 1 min) se pidió hace menos de 1 minuto. */
    private boolean requestedRecently(User u) {
        Instant limit = Instant.now().plus(InvitationPurpose.EMAIL_VERIFICATION.validity()).minus(RESEND_INTERVAL);
        return invitations.findByUserIdAndUsedAtIsNull(u.getId()).stream()
                .anyMatch(i -> i.purpose == InvitationPurpose.EMAIL_VERIFICATION && i.expiresAt.isAfter(limit));
    }

    private void send(String to, String text) {
        try {
            var message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(SUBJECT);
            message.setText(text);
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("No se pudo enviar el mail de verificación de correo", e);   // sin el email (Ley 18.331)
        }
    }

    private static BusinessRuleException invalid() {
        return new BusinessRuleException("INVALID_VERIFICATION_TOKEN", "El enlace no es válido o venció");
    }
}
