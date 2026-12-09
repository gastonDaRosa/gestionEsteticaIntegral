package com.gestionesteticaintegral;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Verifica instalación nueva y actualización desde las migraciones de dev, en bases descartables. */
class MercadoPagoMigrationIntegrationTest {

    @Test
    void installsAllMigrationsInAnEmptyDatabase() throws Exception {
        try (var postgres = new PostgreSQLContainer("postgres:16-alpine")) {
            postgres.start();
            var flyway = migration(postgres, "latest");
            assertEquals(21, flyway.migrate().migrationsExecuted);
            flyway.validate();
            try (var connection = connect(postgres)) {
                assertFinalSchema(connection);
            }
        }
    }

    @Test
    void upgradesDevV18WithoutChangingPreviousHistoryOrExistingData() throws Exception {
        try (var postgres = new PostgreSQLContainer("postgres:16-alpine")) {
            postgres.start();
            assertEquals(18, migration(postgres, "18").migrate().migrationsExecuted);
            try (var connection = connect(postgres); var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE migration_test_history AS SELECT * FROM flyway_schema_history");
                statement.execute("CREATE TABLE migration_test_marker (value text NOT NULL)");
                statement.execute("INSERT INTO migration_test_marker VALUES ('existing dev data')");
                var flyway = migration(postgres, "latest");
                assertEquals(3, flyway.migrate().migrationsExecuted);
                flyway.validate();
                try (var rows = statement.executeQuery("SELECT count(*) FROM (SELECT * FROM migration_test_history EXCEPT SELECT * FROM flyway_schema_history) differences")) {
                    assertTrue(rows.next());
                    assertEquals(0, rows.getInt(1));
                }
                try (var rows = statement.executeQuery("SELECT value FROM migration_test_marker")) {
                    assertTrue(rows.next());
                    assertEquals("existing dev data", rows.getString(1));
                }
                assertFinalSchema(connection);
                assertEquals(0, flyway.migrate().migrationsExecuted);
            }
        }
    }

    private Flyway migration(PostgreSQLContainer postgres, String target) {
        return Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .placeholders(Map.of("seed-initial-services", "false"))
                .target(target).load();
    }

    private Connection connect(PostgreSQLContainer postgres) throws Exception {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    private void assertFinalSchema(Connection connection) throws Exception {
        try (var statement = connection.createStatement()) {
            for (String query : new String[] {
                    "SELECT purpose FROM account_invitations LIMIT 0",
                    "SELECT email_verified_at FROM users LIMIT 0",
                    "SELECT identity_document FROM clients LIMIT 0",
                    "SELECT cancel_requested_at, cancel_idempotency_key, cancel_attempts, cancel_next_attempt_at, cancel_finished_at, cancel_result, cancel_last_error, request_body FROM mercado_pago_orders LIMIT 0"}) {
                try (var rows = statement.executeQuery(query)) {
                    assertTrue(rows.getMetaData().getColumnCount() > 0);
                }
            }
            try (var rows = statement.executeQuery("SELECT count(*), count(DISTINCT version) FROM flyway_schema_history WHERE success AND version IS NOT NULL")) {
                assertTrue(rows.next());
                assertEquals(21, rows.getInt(1));
                assertEquals(21, rows.getInt(2));
            }
        }
    }
}