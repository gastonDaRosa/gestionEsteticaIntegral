package com.gestionesteticaintegral.identity.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.InvitationPurpose;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.AccountInvitationRepository;
import com.gestionesteticaintegral.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * CU07 - Recuperar el acceso. La respuesta hacia afuera es siempre la misma,
 * exista o no la cuenta (CU07 E1, CU03 RN5).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordRecoveryService {

    private static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
    private static final String SUBJECT = "Recuperá tu acceso a Estética & Salud";

    private final UserRepository users;
    private final AccessIdentityRepository identities;
    private final AccountInvitationRepository invitations;
    private final InvitationTokenService tokens;
    private final JavaMailSender mailSender;
    @Value("${app.activation.from:no-reply@localhost}") private String from;
    @Value("${app.recovery.base-url:http://localhost:5173/restablecer-contrasena}") private String recoveryUrl;

    @Transactional
    public void request(String rawEmail) {
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        Optional<User> found = users.findByEmailAccess(email);
        if (found.isEmpty()) return;                              // E1: no se revela
        User u = found.get();
        if (u.getStatus() != UserStatus.ACTIVE) return;           // E3: la destraba Leniza

        if (identities.existsByUserAndProvider(u, AuthProvider.LOCAL)) {
            if (requestedRecently(u)) return;                     // freno anti-spam
            String token = tokens.issue(u, u.getEmailAccess(), InvitationPurpose.PASSWORD_RESET, false);
            send(u.getEmailAccess(),
                    "Hola:\n\n"
                    + "Recibimos un pedido para restablecer la contraseña de tu cuenta.\n"
                    + "Elegí una nueva desde este enlace, válido por 1 hora y de un solo uso:\n\n"
                    + recoveryUrl + "#token=" + token + "\n\n"
                    + "Si no lo pediste, ignorá este mensaje: tu contraseña no cambia.\n\n"
                    + "Estética & Salud");
        } else if (identities.existsByUserAndProvider(u, AuthProvider.GOOGLE)) {   // A2
            send(u.getEmailAccess(),
                    "Hola:\n\n"
                    + "Recibimos un pedido para recuperar el acceso a tu cuenta.\n"
                    + "Tu cuenta ingresa con Google, así que no tiene una contraseña propia en Estética & Salud.\n"
                    + "Para entrar, usá el botón «Continuar con Google».\n\n"
                    + "Si no recordás tu contraseña de Google, podés recuperarla en:\n"
                    + "https://accounts.google.com/signin/recovery\n\n"
                    + "Si no lo pediste, ignorá este mensaje.\n\n"
                    + "Estética & Salud");
        }
        // Sin identidad (invitación pendiente): no se envía nada.
    }

    /** Un PASSWORD_RESET pendiente cuyo vencimiento está a más de (1 h - 1 min) se pidió hace menos de 1 minuto. */
    private boolean requestedRecently(User u) {
        Instant limit = Instant.now().plus(InvitationPurpose.PASSWORD_RESET.validity()).minus(RESEND_INTERVAL);
        return invitations.findByUserIdAndUsedAtIsNull(u.getId()).stream()
                .anyMatch(i -> i.purpose == InvitationPurpose.PASSWORD_RESET && i.expiresAt.isAfter(limit));
    }

    /** Un fallo del SMTP no puede cambiar la respuesta: revelaría que la cuenta existe. */
    private void send(String to, String text) {
        try {
            var message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(SUBJECT);
            message.setText(text);
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("No se pudo enviar el mail de recuperación de acceso", e);   // sin el email (Ley 18.331)
        }
    }
}
