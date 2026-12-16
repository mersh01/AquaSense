package com.aquasense.shared.tenant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

@Component
public class TenantDatabaseSynchronization {

    private final JdbcTemplate jdbcTemplate;

    public TenantDatabaseSynchronization(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void bindCurrentTenantToTransaction() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TenantContext.getTenantId().ifPresent(this::setLocalTenant);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                jdbcTemplate.execute("SELECT set_config('app.tenant_id', '', true)");
            }
        });
    }

    public void setLocalTenant(UUID tenantId) {
        jdbcTemplate.queryForObject(
                "SELECT set_config('app.tenant_id', ?, true)",
                String.class,
                tenantId.toString());
    }

    public void setLocalUser(UUID userId) {
        jdbcTemplate.queryForObject(
                "SELECT set_config('app.user_id', ?, true)",
                String.class,
                userId.toString());
    }
}