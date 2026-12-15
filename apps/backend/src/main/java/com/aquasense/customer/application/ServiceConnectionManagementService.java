package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import com.aquasense.customer.infrastructure.CustomerAccountRepository;
import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ServiceConnectionManagementService {

    public static final String STATUS_ACTIVE = "ACTIVE";

    private final ServiceConnectionRepository connectionRepository;
    private final CustomerAccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final CustomerAccessContext accessContext;

    public ServiceConnectionManagementService(
            ServiceConnectionRepository connectionRepository,
            CustomerAccountRepository accountRepository,
            CustomerRepository customerRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            CustomerAccessContext accessContext) {
        this.connectionRepository = connectionRepository;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.accessContext = accessContext;
    }

    @Transactional(readOnly = true)
    public Page<ServiceConnectionEntity> list(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return connectionRepository.findByTenantId(tenantId, pageable);
    }

    @Transactional(readOnly = true)
    public ServiceConnectionEntity get(UUID connectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        return connectionRepository
                .findByTenantIdAndId(tenantId, connectionId)
                .orElseThrow(() -> new ServiceConnectionNotFoundException(connectionId));
    }

    @Transactional
    public ServiceConnectionEntity create(
            UUID customerId,
            UUID accountId,
            UUID organizationUnitId,
            String connectionNumber,
            String serviceType,
            String serviceAddress) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = accessContext.requireUserId(tenantId);

        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        unitAccessEvaluator.assertCanManage(userId, tenantId, organizationUnitId);

        customerRepository
                .findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
        CustomerAccountEntity account = accountRepository
                .findByTenantIdAndId(tenantId, accountId)
                .orElseThrow(() -> new CustomerAccountNotFoundException(accountId));
        if (!account.getCustomerId().equals(customerId)) {
            throw new CustomerAccountMismatchException(accountId, customerId);
        }
        if (connectionRepository.existsByTenantIdAndConnectionNumber(tenantId, connectionNumber)) {
            throw new DuplicateConnectionNumberException(connectionNumber);
        }

        ServiceConnectionEntity entity = new ServiceConnectionEntity();
        entity.setTenantId(tenantId);
        entity.setCustomerId(customerId);
        entity.setAccountId(accountId);
        entity.setOrganizationUnitId(organizationUnitId);
        entity.setConnectionNumber(connectionNumber);
        entity.setServiceType(serviceType);
        entity.setStatus(STATUS_ACTIVE);
        entity.setServiceAddress(serviceAddress);
        entity.setInstalledAt(java.time.Instant.now());
        return connectionRepository.save(entity);
    }
}