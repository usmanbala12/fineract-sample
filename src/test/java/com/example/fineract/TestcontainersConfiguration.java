package com.example.fineract;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * A real PostgreSQL for tests that touch the database.
 *
 * <p>Deliberately not H2: the migration uses {@code TIMESTAMPTZ}, partial
 * indexes and CHECK constraints, and the idempotency guarantee rests on a unique
 * constraint. Simulating those on another engine would test the simulation.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:16");
    }
}
