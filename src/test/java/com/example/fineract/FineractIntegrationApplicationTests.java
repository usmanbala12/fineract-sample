package com.example.fineract;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Verifies the whole context starts: the Fineract RestClient bean, the JPA
 * mappings, and Flyway running the migration against a real PostgreSQL.
 *
 * <p>Because {@code spring.jpa.hibernate.ddl-auto=validate}, this also fails if
 * the entity and the migration ever drift apart. No running Fineract is needed —
 * nothing calls out at startup.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FineractIntegrationApplicationTests {

    @Test
    void contextLoads() {
    }
}
