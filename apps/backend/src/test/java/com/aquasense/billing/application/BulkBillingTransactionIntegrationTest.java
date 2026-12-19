package com.aquasense.billing.application;

import com.aquasense.shared.tenant.MissingTenantContextException;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BulkBillingTransactionIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private BulkBillingTransaction transactions;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void bindsTheCurrentTenantToPostgresBeforeEachOperationAndFailsClosedWithoutOne() {
        try {
            for (int i = 0; i < 2; i++) {
                UUID tenantId = UUID.randomUUID();
                TenantContext.setTenantId(tenantId);
                UUID databaseTenant = transactions.execute(() ->
                        jdbc.queryForObject("select current_setting('app.tenant_id')::uuid", UUID.class));
                assertThat(databaseTenant).isEqualTo(tenantId);
            }
        } finally {
            TenantContext.clear();
        }
        assertThatThrownBy(() -> transactions.execute(() -> "unreachable"))
                .isInstanceOf(MissingTenantContextException.class);
    }
}
