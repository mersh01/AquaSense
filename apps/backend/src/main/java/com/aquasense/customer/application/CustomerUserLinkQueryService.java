package com.aquasense.customer.application;

import com.aquasense.customer.api.CustomerUserLinkQueryApi;
import com.aquasense.customer.infrastructure.CustomerUserLinkEntity;
import com.aquasense.customer.infrastructure.CustomerUserLinkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerUserLinkQueryService implements CustomerUserLinkQueryApi {

    private final CustomerUserLinkRepository customerUserLinkRepository;

    public CustomerUserLinkQueryService(CustomerUserLinkRepository customerUserLinkRepository) {
        this.customerUserLinkRepository = customerUserLinkRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findActiveCustomerIdForUser(UUID tenantId, UUID userId) {
        return customerUserLinkRepository
                .findByTenantIdAndUserIdAndStatus(tenantId, userId, CustomerUserLinkEntity.STATUS_ACTIVE)
                .map(CustomerUserLinkEntity::getCustomerId);
    }
}