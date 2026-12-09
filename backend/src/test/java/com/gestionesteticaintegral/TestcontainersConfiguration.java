package com.gestionesteticaintegral;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Postgres real para los tests de integración. Spring crea el contenedor como un bean,
 * lo arranca una vez por contexto de test y, gracias a @ServiceConnection, toma de él
 * la URL, el usuario y la contraseña del datasource. Flyway aplica las migraciones al
 * arrancar, igual que en la aplicación.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** Misma versión que docker/docker-compose.yml. */
    private static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse("postgres:16-alpine");

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(POSTGRES_IMAGE);
    }
}
