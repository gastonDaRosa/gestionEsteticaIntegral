package com.gestionesteticaintegral.identity.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.AccessIdentity;
import com.gestionesteticaintegral.domain.AuthProvider;
import com.gestionesteticaintegral.domain.Role;
import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.domain.UserStatus;
import com.gestionesteticaintegral.repository.AccessIdentityRepository;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class DemoUsersInitializerIntegrationTest {
    @Autowired
    UserRepository users;
    @Autowired
    AccessIdentityRepository identities;
    @Autowired
    ClientRepository clients;
    @Autowired
    PasswordEncoder encoder;
    @Autowired
    LocalUserDetailsService login;

    private DemoUsersInitializer initializer(String password) {
        var environment = new StandardEnvironment();
        environment.setActiveProfiles("dev");
        return new DemoUsersInitializer(users, identities, clients, encoder, environment, password);
    }

    @Test
    void createsLoginReadyRolesPermissionsAndCustomerProfileIdempotently() {
        initializer("Demo!Tulipan789").run(null);
        long count = users.count();
        var admin = users.findByEmailAccess("admin@demo.example.test").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(login.loadUserByUsername(admin.getEmailAccess()).isEnabled()).isTrue();
        var identity = identities.findByProviderAndProviderSubject(AuthProvider.LOCAL, admin.getEmailAccess())
                .orElseThrow();
        assertThat(identity.getPasswordHash()).isNotEqualTo("Demo!Tulipan789");
        assertThat(encoder.matches("Demo!Tulipan789", identity.getPasswordHash())).isTrue();
        var services = users.findByEmailAccess("servicios@demo.example.test").orElseThrow();
        assertThat(services.getPermissions()).containsExactly(User.Permission.MANAGE_SERVICES);
        var agenda = users.findByEmailAccess("agenda@demo.example.test").orElseThrow();
        assertThat(agenda.getPermissions()).containsExactly(User.Permission.MANAGE_AGENDA);
        var restricted = users.findByEmailAccess("sinpermisos@demo.example.test").orElseThrow();
        assertThat(restricted.getRole()).isEqualTo(Role.COLLABORATOR);
        assertThat(restricted.getPermissions()).isEmpty();
        var customer = users.findByEmailAccess("cliente@demo.example.test").orElseThrow();
        assertThat(customer.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(clients.findByUserId(customer.getId())).isPresent();

        services.changeStatus(UserStatus.DISABLED);
        services.setPermissions(Set.of());
        initializer("Different!Password789").run(null);
        assertThat(users.count()).isEqualTo(count);
        assertThat(services.getStatus()).isEqualTo(UserStatus.DISABLED);
        assertThat(services.getPermissions()).isEmpty();
        assertThat(encoder.matches("Demo!Tulipan789", identity.getPasswordHash())).isTrue();
    }

    @Test
    void neverPromotesOrAddsCredentialsToAnExistingAccount() {
        var existing = users.saveAndFlush(User.registerCustomer("admin@demo.example.test", null));
        existing.changeStatus(UserStatus.BLOCKED);
        initializer("Demo!Tulipan789").run(null);
        assertThat(existing.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(existing.getStatus()).isEqualTo(UserStatus.BLOCKED);
        assertThat(identities.existsByUserAndProvider(existing, AuthProvider.LOCAL)).isFalse();
    }

    @Test
    void doesNotCreateAnAccountWhenTheLocalIdentityAlreadyUsesItsEmail() {
        var existing = users.saveAndFlush(User.registerCustomer("different@demo.example.test", null));
        identities.saveAndFlush(
                AccessIdentity.forLocal(existing, "admin@demo.example.test", encoder.encode("Original!Pass789")));
        initializer("Demo!Tulipan789").run(null);
        assertThat(users.findByEmailAccess("admin@demo.example.test")).isEmpty();
    }
}
