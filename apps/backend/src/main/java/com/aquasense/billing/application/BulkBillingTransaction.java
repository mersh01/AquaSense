package com.aquasense.billing.application;

import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

/** Programmatic transactions do not pass through the @Transactional tenant aspect. */
@Component
class BulkBillingTransaction {

    private final TransactionTemplate transactions;
    private final TenantDatabaseSynchronization database;

    BulkBillingTransaction(TransactionTemplate transactions, TenantDatabaseSynchronization database) {
        this.transactions = transactions;
        this.database = database;
    }

    <T> T execute(Supplier<T> operation) {
        return transactions.execute(status -> {
            database.setLocalTenant(TenantContext.requireTenantId());
            return operation.get();
        });
    }

    void executeWithoutResult(Runnable operation) {
        execute(() -> {
            operation.run();
            return null;
        });
    }
}
