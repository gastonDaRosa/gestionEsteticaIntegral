package com.gestionesteticaintegral.identity.service;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.clients.service.IdentityDocuments;
import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuditLog;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.InvitationPurpose;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.identity.controller.AdminUsersController;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.AccountInvitationRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.exception.BusinessRuleException;
import com.gestionesteticaintegral.shared.exception.ResourceNotFoundException;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminUsersService {
    private final UserRepository users;
    private final ClientRepository clients;
    private final AccessIdentityRepository identities;
    private final AccountInvitationRepository invitations;
    private final PasswordEncoder encoder;
    private final JavaMailSender mail;
    private final EntityManager em;
    private final InvitationTokenService tokens;
    @Value("${app.activation.base-url:http://localhost:5173/activar-cuenta}") private String activationUrl;
    @Value("${app.activation.from:no-reply@localhost}") private String from;

    public record Account(UUID id, String name, String email, String phone, Role role, UserStatus status,
            Set<User.Permission> permissions, UUID clientId, boolean hasAccess, String identityDocument) {}

    @Transactional(readOnly = true)
    public Page<Account> list(Role role, int page) {
        var pageable = PageRequest.of(Math.max(0, page), 20, Sort.by("createdAt").descending());
        return (role == null ? users.findAll(pageable) : users.findByRole(role, pageable)).map(this::view);
    }

    public record Candidate(UUID id, String name, String phone) {}
    @Transactional(readOnly = true)
    public Page<Candidate> candidates(String name, int page) {
        return clients.findByFirstNameContainingIgnoreCase(name, PageRequest.of(Math.max(0, page), 20))
                .map(c -> new Candidate(c.getId(), c.getFirstName() + " " + Objects.toString(c.getLastName(), ""), c.getUser().getPhone()));
    }

    private User require(UUID id) {
        return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
    }

    private void authorizeActor(UUID actor) {
        User user = require(actor);
        if (user.getRole() != Role.ADMIN || user.getStatus() != UserStatus.ACTIVE)
            throw new org.springframework.security.access.AccessDeniedException("Se requiere un Administrador habilitado");
    }

    @Transactional(readOnly = true)
    public Account get(UUID id) { return view(require(id)); }

    public Account view(User u) {
        var client = clients.findByUserId(u.getId()).orElse(null);
        String name = u.getDisplayName();
        if (name == null && client != null) name = client.getFirstName() + " " + Objects.toString(client.getLastName(), "");
        return new Account(u.getId(), name, u.getEmailAccess(), u.getPhone(), u.getRole(), u.getStatus(),
                u.getPermissions(), client == null ? null : client.getId(), hasAccess(u),
                client == null ? null : client.getIdentityDocument());
    }

    private boolean hasAccess(User u) {
        return identities.existsByUserAndProvider(u, AuthProvider.LOCAL)
                || identities.existsByUserAndProvider(u, AuthProvider.GOOGLE);
    }

    private void rule(boolean invalid, String message) {
        if (invalid) throw new BusinessRuleException("ACCOUNT_RULE", message);
    }

    private String snapshot(User u) {
        return "role=" + u.getRole() + ";status=" + u.getStatus() + ";permissions=" + u.getPermissions()
                + ";email=" + u.getEmailAccess() + ";phone=" + u.getPhone() + ";name=" + u.getDisplayName();
    }

    private void audit(UUID actor, User target, String before, String operation) {
        em.persist(new AuditLog(require(actor), "User:" + operation, target.getId(), before, snapshot(target), Instant.now()));
    }

    private void unique(String email, String phone, UUID except) {
        users.findByEmailAccess(email).ifPresent(u -> rule(!u.getId().equals(except), "El correo ya está registrado"));
        if (phone != null) users.findByPhone(phone).ifPresent(u -> rule(!u.getId().equals(except), "El teléfono ya está registrado"));
        identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, email)
                .ifPresent(i -> rule(!i.getUser().getId().equals(except), "El correo ya tiene credenciales"));
    }

    @Transactional
    public Account create(UUID actor, AdminUsersController.Edit request) {
        users.lockAccounts();
        authorizeActor(actor);
        String identityDocument = IdentityDocuments.normalize(request.identityDocument());
        User user;
        String before = null;
        if (request.clientId() != null) {
            rule(request.role() != Role.CUSTOMER, "La asociación requiere rol Cliente");
            rule(request.verification() == null || request.verification().trim().length() < 10,
                    "Registre el procedimiento utilizado para verificar la identidad");
            var client = clients.lockById(request.clientId()).orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado"));
            user = client.getUser();
            rule(hasAccess(user), "El cliente ya tiene una cuenta de acceso");
            rule(user.getRole() != Role.CUSTOMER, "La cuenta asociada no es Cliente");
            before = snapshot(user);
            // Al asociar un cliente existente, una cédula vacía conserva la que ya tenía.
            if (identityDocument != null) client.changeIdentityDocument(identityDocument);
        } else {
            user = request.role() == Role.CUSTOMER ? User.registerCustomer(request.email(), request.phone())
                    : User.createAdministrativeUser(request.email(), request.phone(), request.role());
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        unique(email, request.phone(), user.getId());
        user.updateContact(email, request.phone());
        user.setDisplayName(request.name().trim());
        user.setPermissions(request.permissions());
        user.changeStatus(UserStatus.DISABLED);
        users.saveAndFlush(user);
        if (request.role() == Role.CUSTOMER && request.clientId() == null) {
            var client = new Client(user, request.name(), null, RegistrationSource.ADMINISTRATIVE);
            client.changeIdentityDocument(identityDocument);
            clients.save(client);
        }
        audit(actor, user, before, "CREATE");
        if (request.clientId() != null)
            em.persist(new AuditLog(require(actor), "User:VERIFY_CLIENT", user.getId(), null, request.verification(), Instant.now()));
        invite(user, true);
        return view(user);
    }

    @Transactional
    public Account update(UUID actor, UUID id, AdminUsersController.Edit request) {
        users.lockAccounts();
        authorizeActor(actor);
        User u = require(id);
        rule(actor.equals(id) && request.role() != u.getRole(), "No puede cambiar su propio rol");
        protectLast(u, request.role(), u.getStatus());
        rule(u.getEmailAccess() == null || !u.getEmailAccess().equalsIgnoreCase(request.email().trim()), "El correo de acceso se cambia mediante una operación específica de verificación; no puede editarse aquí");
        unique(u.getEmailAccess(), request.phone(), id);
        String identityDocument = IdentityDocuments.normalize(request.identityDocument());
        rule(identityDocument != null && request.role() != Role.CUSTOMER, "Solo un Cliente puede tener cédula");
        String before = snapshot(u);
        u.updateContact(u.getEmailAccess(), request.phone());
        u.setDisplayName(request.name().trim());
        u.changeRole(request.role());
        u.setPermissions(request.permissions());
        if (request.role() == Role.CUSTOMER) {
            var client = clients.findByUserId(id)
                    .orElseGet(() -> clients.save(new Client(u, request.name(), null, RegistrationSource.ADMINISTRATIVE)));
            // En la edición la cédula se reemplaza; vacía la quita.
            client.changeIdentityDocument(identityDocument);
        }
        audit(actor, u, before, "UPDATE");
        return view(u);
    }

    private void protectLast(User u, Role nextRole, UserStatus nextStatus) {
        if (u.getRole() == Role.ADMIN && u.getStatus() == UserStatus.ACTIVE
                && (nextRole != Role.ADMIN || nextStatus != UserStatus.ACTIVE)) {
            long count = users.findAll().stream().filter(a -> a.getRole() == Role.ADMIN && a.getStatus() == UserStatus.ACTIVE).count();
            rule(count <= 1, "Debe conservarse al menos un Administrador habilitado");
        }
    }

    @Transactional
    public Account status(UUID actor, UUID id, boolean enabled) {
        users.lockAccounts();
        authorizeActor(actor);
        User u = require(id);
        rule(actor.equals(id) && !enabled, "No puede deshabilitar su propia cuenta");
        rule(enabled && !hasAccess(u), "La cuenta debe completar la activación antes de habilitarse");
        var next = enabled ? UserStatus.ACTIVE : UserStatus.DISABLED;
        protectLast(u, u.getRole(), next);
        String before = snapshot(u);
        u.changeStatus(next);
        if (!enabled) invitations.findByUserIdAndUsedAtIsNull(id).forEach(i -> i.usedAt = Instant.now());
        audit(actor, u, before, enabled ? "ENABLE" : "DISABLE");
        return view(u);
    }

    @Transactional
    public void resend(UUID actor, UUID id) {
        users.lockAccounts();
        authorizeActor(actor);
        User u = require(id);
        rule(hasAccess(u), "La cuenta ya tiene acceso; utilice recuperación de acceso");
        invite(u, true);
        audit(actor, u, snapshot(u), "INVITE");
    }

    private void invite(User u, boolean enable) {
        sendInvitation(u, u.getEmailAccess(), enable, InvitationPurpose.INVITATION);
    }

    @Transactional
    public void changeEmail(UUID actor, UUID id, String email) {
        users.lockAccounts();
        authorizeActor(actor);
        User u = require(id);
        rule(!identities.existsByUserAndProvider(u, AuthProvider.LOCAL), "El cambio requiere credenciales locales. La identidad de Google no se modifica");
        email = email.trim().toLowerCase(Locale.ROOT);
        rule(email.equals(u.getEmailAccess()), "El correo debe ser diferente al actual");
        unique(email, null, id);
        sendInvitation(u, email, false, InvitationPurpose.EMAIL_CHANGE);
        audit(actor, u, snapshot(u), "REQUEST_EMAIL_CHANGE");
    }

    private void sendInvitation(User u, String email, boolean enable, InvitationPurpose purpose) {
        String token = tokens.issue(u, email, purpose, enable);
        var message = new SimpleMailMessage();
        message.setFrom(from); message.setTo(email); message.setSubject("Verificá tu acceso a Estética & Salud");
        message.setText("Creá tu contraseña usando este enlace de un solo uso, válido durante 24 horas:\n" + activationUrl + "#token=" + token);
        mail.send(message);
    }

    @Transactional
    public void activate(AdminUsersController.Activation request) {
        users.lockAccounts();
        var invitation = invitations.findByTokenHash(InvitationTokenService.hash(request.token()))
                .orElseThrow(() -> new BusinessRuleException("INVALID_INVITATION", "El enlace no es válido o venció"));
        rule(invitation.usedAt != null || !invitation.expiresAt.isAfter(Instant.now()), "El enlace no es válido o venció");
        // Solo invitaciones y cambios de correo: los demás enlaces tienen su propio endpoint
        rule(invitation.purpose != InvitationPurpose.INVITATION && invitation.purpose != InvitationPurpose.EMAIL_CHANGE,
                "El enlace no es válido o venció");
        User u = require(invitation.userId);
        if (invitation.purpose == InvitationPurpose.INVITATION)
            rule(hasAccess(u) || !invitation.email.equals(u.getEmailAccess()), "La cuenta ya tiene acceso o cambió su correo");
        unique(invitation.email, null, u.getId());
        String emailPart = invitation.email.split("@")[0].toLowerCase(Locale.ROOT);
        rule(emailPart.length() >= 4 && request.password().toLowerCase(Locale.ROOT).contains(emailPart), "La contraseña no puede contener tu email");
        String before = snapshot(u);
        boolean emailChange = invitation.purpose == InvitationPurpose.EMAIL_CHANGE;
        if (emailChange) {
            var identity = identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, u.getEmailAccess())
                    .orElseThrow(() -> new BusinessRuleException("NO_LOCAL_ACCESS", "La cuenta no tiene acceso local"));
            identity.changeLocalEmail(invitation.email);
            identity.changePasswordHash(encoder.encode(request.password()));
            u.updateContact(invitation.email, u.getPhone());
        } else identities.save(AccessIdentity.forLocal(u, u.getEmailAccess(), encoder.encode(request.password())));
        invitation.usedAt = Instant.now();
        u.markEmailVerified(invitation.usedAt);   // abrió el enlace que llegó a ese correo
        if (invitation.enableOnActivation) u.changeStatus(UserStatus.ACTIVE);
        audit(u.getId(), u, before, emailChange ? "VERIFY_EMAIL_CHANGE" : "ACTIVATE");
    }
}
