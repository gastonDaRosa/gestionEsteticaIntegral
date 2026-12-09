package com.gestionesteticaintegral.identity.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.Client;
import com.gestionesteticaintegral.domain.RegistrationSource;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.User.Permission;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;

/** Explicitly enabled local fixtures; never repairs or promotes existing accounts. */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "app.demo-users.enabled", havingValue = "true")
public class DemoUsersInitializer implements ApplicationRunner {
    private record Demo(String email, String name, Role role, Set<Permission> permissions) {}

    private static final List<Demo> ACCOUNTS = List.of(
            new Demo("admin@demo.example.test", "Administrador demo", Role.ADMIN, Set.of()),
            new Demo("cliente@demo.example.test", "Cliente demo", Role.CUSTOMER, Set.of()),
            new Demo("servicios@demo.example.test", "Colaborador servicios", Role.COLLABORATOR, Set.of(Permission.MANAGE_SERVICES)),
            new Demo("agenda@demo.example.test", "Colaborador agenda", Role.COLLABORATOR, Set.of(Permission.MANAGE_AGENDA)),
            new Demo("sinpermisos@demo.example.test", "Colaborador sin permisos", Role.COLLABORATOR, Set.of()));

    private final UserRepository users;
    private final AccessIdentityRepository identities;
    private final ClientRepository clients;
    private final PasswordEncoder encoder;
    private final Environment environment;
    private final String password;

    public DemoUsersInitializer(UserRepository users, AccessIdentityRepository identities,
            ClientRepository clients, PasswordEncoder encoder, Environment environment,
            @Value("${app.demo-users.password:}") String password) {
        this.users = users;
        this.identities = identities;
        this.clients = clients;
        this.encoder = encoder;
        this.environment = environment;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Fail closed for mixed profiles too, even if a custom production profile has another name.
        if (!Set.copyOf(Arrays.asList(environment.getActiveProfiles())).equals(Set.of("dev"))) {
            throw new IllegalStateException("Los usuarios demo requieren exclusivamente el perfil dev");
        }
        validatePassword();
        for (Demo demo : ACCOUNTS) {
            if (users.findByEmailAccess(demo.email()).isPresent()
                    || identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, demo.email()).isPresent()) {
                continue;
            }
            User user = demo.role() == Role.CUSTOMER ? User.registerCustomer(demo.email(), null)
                    : User.createAdministrativeUser(demo.email(), null, demo.role());
            user.setDisplayName(demo.name());
            user.setPermissions(demo.permissions());
            user.markEmailVerified(Instant.now());   // direcciones example.test: no hay mail que verificar
            users.save(user);
            identities.save(AccessIdentity.forLocal(user, demo.email(), encoder.encode(password)));
            if (demo.role() == Role.CUSTOMER) {
                clients.save(new Client(user, "Cliente", "demo", RegistrationSource.ADMINISTRATIVE));
            }
        }
        // Flush before returning so any failure rolls back the entire batch.
        users.flush();
    }

    private void validatePassword() {
        if (password == null || password.isBlank() || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72
                || Set.of("12345678", "123456789", "password", "contraseña", "qwerty123")
                        .contains(password.toLowerCase(java.util.Locale.ROOT))) {
            throw new IllegalStateException("Definí DEMO_USERS_PASSWORD: entre 8 caracteres y 72 bytes, no una contraseña común");
        }
        String lower = password.toLowerCase(java.util.Locale.ROOT);
        for (Demo demo : ACCOUNTS) {
            if (lower.contains(demo.email().split("@")[0])) {
                throw new IllegalStateException("DEMO_USERS_PASSWORD no debe contener el identificador de ninguna cuenta demo");
            }
        }
    }
}
