package com.aquasense.translation;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class TranslationRowLevelSecurityIntegrationTest extends PostgresIntegrationTest {

    private static final String APP_USER = "aquasense_app";
    private static final String APP_PASSWORD = "aquasense_test_password";

    @Autowired
    private TenantManagementService tenantManagementService;

    @Value("${spring.datasource.url}")
    private String jdbcUrl;

    private UUID tenantA;
    private UUID tenantB;

    @BeforeEach
    void setUp() {
        tenantA = tenantManagementService
                .create("Translation RLS A", "TEN-TRL-A-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantB = tenantManagementService
                .create("Translation RLS B", "TEN-TRL-B-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
    }

    @Test
    void tenantLanguagesAreIsolatedAndPlatformPacksAreReadOnly() throws Exception {
        assertThat(countTenantLanguages(tenantA)).isEqualTo(1);
        assertThat(countTenantLanguages(tenantB)).isEqualTo(1);
        assertThat(countTenantLanguages(null)).isZero();
        assertThat(countPlatformTranslations()).isGreaterThan(0);

        try (Connection connection = appConnection()) {
            setTenant(connection, tenantA);
            try (PreparedStatement insert = connection.prepareStatement(
                    """
                    INSERT INTO translations (tenant_id, language_code, translation_key, value, status)
                    VALUES (?, 'en', 'inventory.title', 'Tenant A inventory', 'PUBLISHED')
                    """)) {
                insert.setObject(1, tenantA);
                assertThat(insert.executeUpdate()).isEqualTo(1);
            }
        }

        assertThat(countTranslations(tenantA)).isEqualTo(1);
        assertThat(countTranslations(tenantB)).isZero();

        try (Connection connection = appConnection()) {
            setTenant(connection, tenantA);
            assertThatThrownBy(() -> {
                        try (PreparedStatement insert = connection.prepareStatement(
                                """
                                INSERT INTO platform_translations (language_code, translation_key, value, status)
                                VALUES ('en', 'common.cancel', 'Cancel', 'PUBLISHED')
                                """)) {
                            insert.executeUpdate();
                        }
                    })
                    .isInstanceOf(SQLException.class);
        }
    }

    private int countTenantLanguages(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenant(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM tenant_languages")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countTranslations(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenant(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM translations")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countPlatformTranslations() throws Exception {
        try (Connection connection = appConnection()) {
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM platform_translations")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private Connection appConnection() throws Exception {
        String url = jdbcUrl.replaceAll("[?&]user=[^&]*", "").replaceAll("[?&]password=[^&]*", "");
        Properties props = new Properties();
        props.setProperty("user", APP_USER);
        props.setProperty("password", APP_PASSWORD);
        return DriverManager.getConnection(url, props);
    }

    private void setTenant(Connection connection, UUID tenantId) throws Exception {
        String value = tenantId == null ? "" : tenantId.toString();
        try (PreparedStatement ps = connection.prepareStatement("SELECT set_config('app.tenant_id', ?, false)")) {
            ps.setString(1, value);
            ps.execute();
        }
    }
}
