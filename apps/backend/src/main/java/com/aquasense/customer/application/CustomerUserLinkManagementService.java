package com.aquasense.customer.application;

import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.api.CustomerUserLinkCommandApi;
import com.aquasense.customer.infrastructure.CustomerUserLinkEntity;
import com.aquasense.customer.infrastructure.CustomerUserLinkRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CustomerUserLinkManagementService implements CustomerUserLinkCommandApi {

    private final CustomerUserLinkRepository customerUserLinkRepository;
    private final CustomerQueryApi customerQueryApi;
    private final CustomerAccessContext customerAccessContext;

    public CustomerUserLinkManagementService(
            CustomerUserLinkRepository customerUserLinkRepository,
            CustomerQueryApi customerQueryApi,
            CustomerAccessContext customerAccessContext) {
        this.customerUserLinkRepository = customerUserLinkRepository;
        this.customerQueryApi = customerQueryApi;
        this.customerAccessContext = customerAccessContext;
    }

    @Override
    @Transactional
    public void linkPortalUser(UUID customerId, UUID userId) {
        linkUser(customerId, userId);
    }

    @Override
    @Transactional
    public void linkPortalUserSelfService(UUID tenantId, UUID customerId, UUID userId) {
        customerQueryApi.requireCustomerInTenant(tenantId, customerId);
        if (customerUserLinkRepository.existsByTenantIdAndUserId(tenantId, userId)) {
            throw new DuplicateCustomerUserLinkException(userId);
        }
        CustomerUserLinkEntity entity = new CustomerUserLinkEntity();
        entity.setTenantId(tenantId);
        entity.setCustomerId(customerId);
        entity.setUserId(userId);
        entity.setStatus(CustomerUserLinkEntity.STATUS_ACTIVE);
        customerUserLinkRepository.save(entity);
    }

    @Transactional
    public CustomerUserLinkEntity linkUser(UUID customerId, UUID userId) {
        UUID tenantId = TenantContext.requireTenantId();
        customerAccessContext.requireUserId(tenantId);
        customerQueryApi.requireCustomerInTenant(tenantId, customerId);
        if (customerUserLinkRepository.existsByTenantIdAndUserId(tenantId, userId)) {
            throw new DuplicateCustomerUserLinkException(userId);
        }
        CustomerUserLinkEntity entity = new CustomerUserLinkEntity();
        entity.setTenantId(tenantId);
        entity.setCustomerId(customerId);
        entity.setUserId(userId);
        entity.setStatus(CustomerUserLinkEntity.STATUS_ACTIVE);
        return customerUserLinkRepository.save(entity);
    }

    @Transactional
    public void deactivate(UUID customerId, UUID userId) {
        UUID tenantId = TenantContext.requireTenantId();
        customerAccessContext.requireUserId(tenantId);
        CustomerUserLinkEntity link = customerUserLinkRepository
                .findByTenantIdAndUserIdAndStatus(tenantId, userId, CustomerUserLinkEntity.STATUS_ACTIVE)
                .filter(row -> customerId.equals(row.getCustomerId()))
                .orElseThrow(() -> new CustomerUserLinkNotFoundException(userId));
        link.setStatus(CustomerUserLinkEntity.STATUS_INACTIVE);
        customerUserLinkRepository.save(link);
    }
}