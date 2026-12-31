package com.aquasense.customer.application;

import com.aquasense.customer.api.CustomerSelfServiceApi;
import com.aquasense.customer.infrastructure.CustomerAccountOwnershipHistoryRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerSelfService implements CustomerSelfServiceApi {

    private final ServiceConnectionRepository connections;
    private final CustomerAccountOwnershipHistoryRepository ownership;
    private final CustomerManagementService customers;

    public CustomerSelfService(
            ServiceConnectionRepository connections,
            CustomerAccountOwnershipHistoryRepository ownership,
            CustomerManagementService customers) {
        this.connections = connections;
        this.ownership = ownership;
        this.customers = customers;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Connection> connections(UUID customerId, Pageable pageable) {
        return connections.search(TenantContext.requireTenantId(), null, customerId, null, null, pageable)
                .map(c -> new Connection(
                        c.getId(), c.getConnectionNumber(), c.getStatus(), c.getServiceAddress(),
                        c.getServiceLatitude(), c.getServiceLongitude()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> currentOwnershipStart(UUID customerId, UUID connectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        return connections.findByTenantIdAndId(tenantId, connectionId)
                .filter(c -> customerId.equals(c.getCustomerId()))
                .flatMap(c -> ownership.findByTenantIdAndAccountIdAndEffectiveUntilIsNull(tenantId, c.getAccountId()))
                .filter(period -> customerId.equals(period.getCustomerId()))
                .map(period -> period.getEffectiveFrom());
    }

    @Override
    @Transactional
    public void updateContact(UUID customerId, String phone, String email, String address) {
        customers.update(customerId, null, phone, email, address, null);
    }
}
