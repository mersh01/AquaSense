package com.aquasense.shared.tenant;

import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class TenantTransactionAspect {

    private final TenantDatabaseSynchronization tenantDatabaseSynchronization;

    public TenantTransactionAspect(TenantDatabaseSynchronization tenantDatabaseSynchronization) {
        this.tenantDatabaseSynchronization = tenantDatabaseSynchronization;
    }

    @Before("(within(com.aquasense.organization..*) || within(com.aquasense.customer..*) "
            + "|| within(com.aquasense.device..*) || within(com.aquasense.telemetry..*) "
            + "|| within(com.aquasense.platform.application.TenantSettingsService)) "
            + "&& @annotation(org.springframework.transaction.annotation.Transactional)")
    public void bindTenantContextForTenantScopedTransactions() {
        tenantDatabaseSynchronization.bindCurrentTenantToTransaction();
    }
}