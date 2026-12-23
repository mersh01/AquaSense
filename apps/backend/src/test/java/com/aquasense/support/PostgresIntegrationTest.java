package com.aquasense.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.sql.SQLException;

public abstract class PostgresIntegrationTest {

    private static final String APP_USER = "aquasense_app";
    private static final String APP_PASSWORD = "aquasense_test_password";

    @DynamicPropertySource
    static void registerDatasource(DynamicPropertyRegistry registry) throws IOException, SQLException {
        if ("true".equalsIgnoreCase(System.getenv("CI_USE_LOCAL_POSTGRES"))) {
            registry.add("spring.datasource.url", () -> System.getenv().getOrDefault(
                    "SPRING_DATASOURCE_URL", "jdbc:postgresql://localhost:5432/aquasense"));
            registry.add("spring.datasource.username", () -> appRoleEnabled()
                    ? APP_USER
                    : System.getenv().getOrDefault("SPRING_DATASOURCE_USERNAME", "postgres"));
            registry.add("spring.datasource.password", () -> appRoleEnabled()
                    ? APP_PASSWORD
                    : System.getenv().getOrDefault("SPRING_DATASOURCE_PASSWORD", "postgres"));
            registry.add(
                    "spring.flyway.user",
                    () -> System.getenv().getOrDefault("AQUASENSE_TEST_FLYWAY_USER", "postgres"));
            registry.add(
                    "spring.flyway.password",
                    () -> System.getenv().getOrDefault("AQUASENSE_TEST_FLYWAY_PASSWORD", "postgres"));
        } else {
            var postgres = EmbeddedPostgresSupport.postgres();
            registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
            registry.add("spring.datasource.username", () -> appRoleEnabled() ? APP_USER : "postgres");
            registry.add("spring.datasource.password", () -> appRoleEnabled() ? APP_PASSWORD : "");
            registry.add("spring.flyway.user", () -> "postgres");
            registry.add("spring.flyway.password", () -> "");
        }
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    /**
     * Default on so integration tests exercise PostgreSQL RLS like production.
     * Set {@code AQUASENSE_TEST_USE_POSTGRES_SUPERUSER=true} to restore the old bypass.
     */
    private static boolean appRoleEnabled() {
        return !"true".equalsIgnoreCase(System.getenv("AQUASENSE_TEST_USE_POSTGRES_SUPERUSER"));
    }
}