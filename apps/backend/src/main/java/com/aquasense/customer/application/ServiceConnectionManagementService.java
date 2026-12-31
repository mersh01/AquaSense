package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import com.aquasense.customer.infrastructure.CustomerAccountRepository;
import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionStatusChangeRequestEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionStatusChangeRequestRepository;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ServiceConnectionManagementService {

    public static final String STATUS_ACTIVE = "ACTIVE";

    private final ServiceConnectionRepository connectionRepository;
    private final ServiceConnectionStatusHistoryRepository statusHistoryRepository;
    private final ServiceConnectionStatusChangeRequestRepository statusChangeRequestRepository;
    private final CustomerAccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final CustomerAccessContext accessContext;
    private final TenantWorkloadQuotaApi workloadQuotaApi;
    private final ServiceConnectionStatusChangePolicyService statusChangePolicyService;
    private final ServiceConnectionAssignmentService assignmentService;
    private final ServiceConnectionSiteLocationService siteLocationService;

    public ServiceConnectionManagementService(
            ServiceConnectionRepository connectionRepository,
            ServiceConnectionStatusHistoryRepository statusHistoryRepository,
            ServiceConnectionStatusChangeRequestRepository statusChangeRequestRepository,
            CustomerAccountRepository accountRepository,
            CustomerRepository customerRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            CustomerAccessContext accessContext,
            TenantWorkloadQuotaApi workloadQuotaApi,
            ServiceConnectionStatusChangePolicyService statusChangePolicyService,
            ServiceConnectionAssignmentService assignmentService,
            ServiceConnectionSiteLocationService siteLocationService) {
        this.connectionRepository = connectionRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.statusChangeRequestRepository = statusChangeRequestRepository;
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.accessContext = accessContext;
        this.workloadQuotaApi = workloadQuotaApi;
        this.statusChangePolicyService = statusChangePolicyService;
        this.assignmentService = assignmentService;
        this.siteLocationService = siteLocationService;
    }

    @Transactional(readOnly = true)
    public Page<ServiceConnectionEntity> list(
            String status, UUID customerId, UUID organizationUnitId, Pageable pageable) {
        return list(status, customerId, organizationUnitId, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ServiceConnectionEntity> list(
            String status, UUID customerId, UUID organizationUnitId, String q, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return connectionRepository.search(tenantId, status, customerId, organizationUnitId, q, pageable);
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
        return create(
                customerId,
                accountId,
                organizationUnitId,
                connectionNumber,
                serviceType,
                serviceAddress,
                null,
                null,
                null,
                null);
    }

    @Transactional
    public ServiceConnectionEntity create(
            UUID customerId,
            UUID accountId,
            UUID organizationUnitId,
            String connectionNumber,
            String serviceType,
            String serviceAddress,
            BigDecimal serviceLatitude,
            BigDecimal serviceLongitude,
            String serviceLocationSource,
            BigDecimal serviceLocationAccuracyMeters) {
        if ((serviceLatitude == null) != (serviceLongitude == null)) {
            throw new InvalidServiceConnectionLocationException(
                    "serviceLatitude and serviceLongitude must both be provided when setting a location");
        }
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
        ServiceConnectionEntity saved = connectionRepository.save(entity);
        assignmentService.recordInitialOrganizationAssignment(saved);
        recordStatusChange(tenantId, saved.getId(), null, STATUS_ACTIVE, userId, "Connection registered");
        if (serviceLatitude != null) {
            String source =
                    serviceLocationSource != null && !serviceLocationSource.isBlank()
                            ? serviceLocationSource
                            : "REGISTRATION";
            siteLocationService.updateServiceLocation(
                    saved.getId(), serviceLatitude, serviceLongitude, source, serviceLocationAccuracyMeters);
            return connectionRepository
                    .findByTenantIdAndId(tenantId, saved.getId())
                    .orElseThrow(() -> new ServiceConnectionNotFoundException(saved.getId()));
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ServiceConnectionStatusChangeRequestEntity> statusChangeRequests(UUID connectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        get(connectionId);
        return statusChangeRequestRepository.findByTenantIdAndConnectionIdOrderByRequestedAtDesc(
                tenantId, connectionId);
    }

    @Transactional(readOnly = true)
    public List<ServiceConnectionStatusChangeRequestEntity> listPendingStatusChangeRequests() {
        UUID tenantId = TenantContext.requireTenantId();
        return statusChangeRequestRepository.findByTenantIdAndStatusOrderByRequestedAtAsc(
                tenantId, ServiceConnectionStatusChangeRequestEntity.STATUS_PENDING);
    }

    @Transactional
    public ServiceConnectionUpdateResult update(
            UUID connectionId, String status, String serviceAddress, String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = accessContext.requireUserId(tenantId);
        ServiceConnectionEntity entity = get(connectionId);

        unitAccessEvaluator.assertCanManage(userId, tenantId, entity.getOrganizationUnitId());

        ServiceConnectionStatusChangeRequestEntity pendingRequest = null;
        if (status != null && !status.equals(entity.getStatus())) {
            ServiceConnectionStatusTransitions.validateTransition(entity.getStatus(), status);
            if (statusChangePolicyService.requiresApproval(tenantId)) {
                pendingRequest = createPendingStatusChangeRequest(
                        tenantId, connectionId, entity.getStatus(), status, notes, userId);
                entity = get(connectionId);
            } else {
                applyStatusChange(tenantId, entity, status, userId, notes);
            }
        }
        if (serviceAddress != null) {
            entity.setServiceAddress(serviceAddress);
        }
        if (pendingRequest != null) {
            return ServiceConnectionUpdateResult.pending(entity, pendingRequest);
        }
        return ServiceConnectionUpdateResult.applied(entity);
    }

    @Transactional
    public ServiceConnectionStatusChangeRequestEntity approveStatusChangeRequest(
            UUID connectionId, UUID requestId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID approverId = accessContext.requireUserId(tenantId);
        ServiceConnectionEntity entity = get(connectionId);
        unitAccessEvaluator.assertCanManage(approverId, tenantId, entity.getOrganizationUnitId());

        ServiceConnectionStatusChangeRequestEntity request = loadStatusChangeRequest(
                tenantId, connectionId, requestId);
        if (!ServiceConnectionStatusChangeRequestEntity.STATUS_PENDING.equals(request.getStatus())) {
            throw new ConnectionStatusChangeRequestNotPendingException(requestId);
        }
        if (approverId.equals(request.getRequestedByUserId())) {
            throw new ConnectionStatusChangeSelfApprovalException();
        }
        if (!entity.getStatus().equals(request.getFromStatus())) {
            throw new ConnectionStatusChangedSinceRequestException(request.getFromStatus(), entity.getStatus());
        }
        ServiceConnectionStatusTransitions.validateTransition(entity.getStatus(), request.getToStatus());
        applyStatusChange(tenantId, entity, request.getToStatus(), approverId, request.getNotes());
        request.setStatus(ServiceConnectionStatusChangeRequestEntity.STATUS_APPLIED);
        request.setDecidedByUserId(approverId);
        request.setDecidedAt(Instant.now());
        return statusChangeRequestRepository.save(request);
    }

    @Transactional
    public ServiceConnectionStatusChangeRequestEntity rejectStatusChangeRequest(
            UUID connectionId, UUID requestId, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID approverId = accessContext.requireUserId(tenantId);
        ServiceConnectionEntity entity = get(connectionId);
        unitAccessEvaluator.assertCanManage(approverId, tenantId, entity.getOrganizationUnitId());

        ServiceConnectionStatusChangeRequestEntity request = loadStatusChangeRequest(
                tenantId, connectionId, requestId);
        if (!ServiceConnectionStatusChangeRequestEntity.STATUS_PENDING.equals(request.getStatus())) {
            throw new ConnectionStatusChangeRequestNotPendingException(requestId);
        }
        if (approverId.equals(request.getRequestedByUserId())) {
            throw new ConnectionStatusChangeSelfApprovalException();
        }
        String trimmedReason = reason != null ? reason.trim() : "";
        if (trimmedReason.isEmpty()) {
            throw new IllegalArgumentException("reason is required");
        }
        if (trimmedReason.length() > 500) {
            throw new IllegalArgumentException("reason must be at most 500 characters");
        }
        request.setStatus(ServiceConnectionStatusChangeRequestEntity.STATUS_REJECTED);
        request.setDecidedByUserId(approverId);
        request.setDecidedAt(Instant.now());
        request.setDecisionReason(trimmedReason);
        return statusChangeRequestRepository.save(request);
    }

    private ServiceConnectionStatusChangeRequestEntity createPendingStatusChangeRequest(
            UUID tenantId,
            UUID connectionId,
            String fromStatus,
            String toStatus,
            String notes,
            UUID requestedByUserId) {
        if (statusChangeRequestRepository.existsByTenantIdAndConnectionIdAndStatus(
                tenantId, connectionId, ServiceConnectionStatusChangeRequestEntity.STATUS_PENDING)) {
            throw new PendingConnectionStatusChangeExistsException(connectionId);
        }
        ServiceConnectionStatusChangeRequestEntity request = new ServiceConnectionStatusChangeRequestEntity();
        request.setTenantId(tenantId);
        request.setConnectionId(connectionId);
        request.setFromStatus(fromStatus);
        request.setToStatus(toStatus);
        request.setNotes(notes);
        request.setRequestedByUserId(requestedByUserId);
        request.setStatus(ServiceConnectionStatusChangeRequestEntity.STATUS_PENDING);
        return statusChangeRequestRepository.save(request);
    }

    private ServiceConnectionStatusChangeRequestEntity loadStatusChangeRequest(
            UUID tenantId, UUID connectionId, UUID requestId) {
        ServiceConnectionStatusChangeRequestEntity request = statusChangeRequestRepository
                .findByTenantIdAndId(tenantId, requestId)
                .orElseThrow(() -> new ServiceConnectionStatusChangeRequestNotFoundException(requestId));
        if (!request.getConnectionId().equals(connectionId)) {
            throw new ServiceConnectionStatusChangeRequestNotFoundException(requestId);
        }
        return request;
    }

    private void applyStatusChange(
            UUID tenantId,
            ServiceConnectionEntity entity,
            String toStatus,
            UUID userId,
            String notes) {
        String from = entity.getStatus();
        entity.setStatus(toStatus);
        recordStatusChange(tenantId, entity.getId(), from, toStatus, userId, notes);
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