package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import com.aquasense.customer.infrastructure.CustomerAccountRepository;
import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionStatusHistoryEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionStatusHistoryRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.platform.api.TenantWorkloadQuotaApi;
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
    private final ServiceConnectionStatusHistoryRepository statusHistoryRepository;
    private final CustomerAccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final CustomerAccessContext accessContext;
    private final TenantWorkloadQuotaApi workloadQuotaApi;

    public ServiceConnectionManagementService(
            ServiceConnectionRepository connectionRepository,
            ServiceConnectionStatusHistoryRepository statusHistoryRepository,
            CustomerAccountRepository accountRepository,
            CustomerRepository customerRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            CustomerAccessContext accessContext,
            TenantWorkloadQuotaApi workloadQuotaApi) {
        this.connectionRepository = connectionRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.accessContext = accessContext;
        this.workloadQuotaApi = workloadQuotaApi;
    }

    @Transactional(readOnly = true)
    public Page<ServiceConnectionEntity> list(
            String status, UUID customerId, UUID organizationUnitId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return connectionRepository.search(tenantId, status, customerId, organizationUnitId, pageable);
    }

    @Transactional(readOnly = true)
    public java.util.List<ServiceConnectionStatusHistoryEntity> statusHistory(UUID connectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        get(connectionId);
        return statusHistoryRepository.findByTenantIdAndConnectionIdOrderByChangedAtDesc(tenantId, connectionId);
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
        workloadQuotaApi.assertCanAdd(tenantId, TenantWorkloadQuotaApi.WorkloadResource.SERVICE_CONNECTIONS);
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
        ServiceConnectionEntity saved = connectionRepository.save(entity);
        recordStatusChange(tenantId, saved.getId(), null, STATUS_ACTIVE, userId, "Connection registered");
        return saved;
    }

    @Transactional
    public ServiceConnectionEntity update(
            UUID connectionId, String status, String serviceAddress, String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = accessContext.requireUserId(tenantId);
        ServiceConnectionEntity entity = get(connectionId);

        unitAccessEvaluator.assertCanManage(userId, tenantId, entity.getOrganizationUnitId());

        if (status != null) {
            ServiceConnectionStatusTransitions.validateTransition(entity.getStatus(), status);
            if (!status.equals(entity.getStatus())) {
                String from = entity.getStatus();
                entity.setStatus(status);
                recordStatusChange(tenantId, connectionId, from, status, userId, notes);
            }
        }
        if (serviceAddress != null) {
            entity.setServiceAddress(serviceAddress);
        }
        return entity;
    }

    private void recordStatusChange(
            UUID tenantId,
            UUID connectionId,
            String fromStatus,
            String toStatus,
            UUID userId,
            String notes) {
        ServiceConnectionStatusHistoryEntity history = new ServiceConnectionStatusHistoryEntity();
        history.setTenantId(tenantId);
        history.setConnectionId(connectionId);
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setChangedByUserId(userId);
        history.setNotes(notes);
        statusHistoryRepository.save(history);
    }
}