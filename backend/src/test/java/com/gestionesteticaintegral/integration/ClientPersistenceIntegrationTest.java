package com.gestionesteticaintegral.integration;

import com.gestionesteticaintegral.TestcontainersConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.gestionesteticaintegral.domain.User;
import com.gestionesteticaintegral.repository.ClientRepository;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.support.fixtures.DomainFixtures;

// Usa PostgreSQL vía Testcontainers y revierte los datos al finalizar cada prueba.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ClientPersistenceIntegrationTest {
    @Autowired TestEntityManager entityManager;
    @Autowired UserRepository users;
    @Autowired ClientRepository clients;

    @Test
    void retrievesClientAndAccountAfterClearingPersistenceContext() {
        User user = users.save(DomainFixtures.customer());
        var client = clients.save(DomainFixtures.client(user));
        var userId = user.getId();
        var clientId = client.getId();
        // Fuerza la escritura y evita que la consulta se resuelva desde la caché de JPA.
        entityManager.flush();
        entityManager.clear();

        var storedUser = users.findByEmailAccess("client@example.test").orElseThrow();
        var storedClient = clients.findByUser(storedUser).orElseThrow();
        assertThat(storedUser.getId()).isEqualTo(userId);
        assertThat(storedClient.getId()).isEqualTo(clientId);
        assertThat(storedClient.getUser().getId()).isEqualTo(userId);
        assertThat(storedClient.getFirstName()).isEqualTo("Ana");
    }

    @Test
    void rejectsDuplicateAccountEmailAtDatabaseLevel() {
        users.saveAndFlush(DomainFixtures.customer());
        // El flush permite comprobar la restricción de unicidad de la base.
        assertThatThrownBy(() -> users.saveAndFlush(DomainFixtures.customer()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
