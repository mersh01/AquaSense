package com.aquasense.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.sql.SQLException;

public abstract class PostgresIntegrationTest {

    @DynamicPropertySource
    static void registerDatasource(DynamicPropertyRegistry registry) throws IOException, SQLException {
        if ("true".equalsIgnoreCase(System.getenv("CI_USE_LOCAL_POSTGRES"))) {
            registry.add("spring.datasource.url", () -> System.getenv().getOrDefault(
                    "SPRING_DATASOURCE_URL", "jdbc:postgresql://localhost:5432/aquasense"));
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault(
                    "SPRING_DATASOURCE_USERNAME", "postgres"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault(
                    "SPRING_DATASOURCE_PASSWORD", "postgres"));
        } else {
            var postgres = EmbeddedPostgresSupport.postgres();
            registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
            registry.add("spring.datasource.username", () -> "postgres");
            registry.add("spring.datasource.password", () -> "");
        }
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }
}