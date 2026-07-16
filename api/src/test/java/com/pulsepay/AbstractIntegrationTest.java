package com.pulsepay;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for integration tests. Boots the full Spring context against a real
 * PostgreSQL instance started via Testcontainers, so JPA mappings, Flyway migrations,
 * SQL-level constraints and pessimistic locking all execute exactly as in production.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("pulsepay")
                    .withUsername("pulsepay")
                    .withPassword("pulsepay");

    static {
        // Singleton container pattern: started once, reused across all test classes,
        // stopped by the Ryuk resource reaper at JVM exit.
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.jwt.secret", () -> "test-secret-value-that-is-definitely-long-enough-32b");
        registry.add("app.jwt.expiration-ms", () -> "3600000");
        registry.add("app.cors.allowed-origins", () -> "http://localhost:3000");
    }
}
