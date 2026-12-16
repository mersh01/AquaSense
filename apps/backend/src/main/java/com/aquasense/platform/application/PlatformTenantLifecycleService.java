package com.aquasense.platform.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.platform.infrastructure.PlatformTenantLifecycleRequestEntity;
import com.aquasense.platform.infrastructure.PlatformTenantLifecycleRequestRepository;
import com.aquasense.platform.infrastructure.TenantEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class PlatformTenantLifecycleService {

    private final PlatformTenantLifecycleRequestRepository requestRepository;
    private final TenantManagementService tenantManagementService;
    private final AuditRecordingApi auditRecordingApi;

    public PlatformTenantLifecycleService(
            PlatformTenantLifecycleRequestRepository requestRepository,
            TenantManagementService tenantManagementService,
            AuditRecordingApi auditRecordingApi) {
        this.requestRepository = requestRepository;
        this.tenantManagementService = tenantManagementService;
        this.auditRecordingApi = auditRecordingApi;
    }

    @Transactional(readOnly = true)
    public List<PlatformTenantLifecycleRequestEntity> listPending() {
        return requestRepository.findByStatusOrderByCreatedAtDesc(PlatformTenantLifecycleRequestEntity.Status.PENDING);
    }

    public PlatformTenantLifecycleRequestEntity requestSuspend(UUID tenantId, String requestedByPrincipal) {
        return createPending(tenantId, PlatformTenantLifecycleRequestEntity.Action.SUSPEND, requestedByPrincipal);
    }

    public PlatformTenantLifecycleRequestEntity requestActivate(UUID tenantId, String requestedByPrincipal) {
        return createPending(tenantId, PlatformTenantLifecycleRequestEntity.Action.ACTIVATE, requestedByPrincipal);
    }

    public ApprovalResult approve(UUID requestId, String approverPrincipal) {
        PlatformTenantLifecycleRequestEntity request = getPending(requestId);
        assertNotSelfApproval(request.getRequestedByPrincipal(), approverPrincipal);
        TenantEntity tenant =
                switch (request.getAction()) {
                    case SUSPEND -> tenantManagementService.suspendImmediate(request.getTenantId());
                    case ACTIVATE -> tenantManagementService.activateImmediate(request.getTenantId());
                };
        complete(request, approverPrincipal, PlatformTenantLifecycleRequestEntity.Status.APPROVED);
        return new ApprovalResult(request, tenant);
    }

    public PlatformTenantLifecycleRequestEntity reject(UUID requestId, String approverPrincipal) {
        PlatformTenantLifecycleRequestEntity request = getPending(requestId);
        assertNotSelfApproval(request.getRequestedByPrincipal(), approverPrincipal);
        complete(request, approverPrincipal, PlatformTenantLifecycleRequestEntity.Status.REJECTED);
        auditRecordingApi.recordPlatformAction(
                "TENANT_LIFECYCLE_REQUEST_REJECTED",
                "TENANT",
                request.getTenantId(),
                Map.of("action", request.getAction().name(), "requestId", request.getId().toString()),
                Map.of("status", request.getStatus().name()));
        return request;
    }

    public record ApprovalResult(PlatformTenantLifecycleRequestEntity request, TenantEntity tenant) {}

    private PlatformTenantLifecycleRequestEntity createPending(
            UUID tenantId, PlatformTenantLifecycleRequestEntity.Action action, String requestedByPrincipal) {
        TenantEntity tenant = tenantManagementService.get(tenantId);
        validateActionAllowed(tenant, action);
        requestRepository
                .findByTenantIdAndActionAndStatus(
                        tenantId, action, PlatformTenantLifecycleRequestEntity.Status.PENDING)
                .ifPresent(existing -> {
                    throw new PendingTenantLifecycleRequestException(action.name());
                });

        PlatformTenantLifecycleRequestEntity entity = new PlatformTenantLifecycleRequestEntity();
        entity.setTenantId(tenantId);
        entity.setAction(action);
        entity.setStatus(PlatformTenantLifecycleRequestEntity.Status.PENDING);
        entity.setRequestedByPrincipal(requestedByPrincipal);
        entity.setCreatedAt(Instant.now());
        PlatformTenantLifecycleRequestEntity saved = requestRepository.save(entity);
        auditRecordingApi.recordPlatformAction(
                "TENANT_LIFECYCLE_CHANGE_REQUESTED",
                "TENANT",
                tenantId,
                Map.of("status", tenant.getStatus().name()),
                Map.of("action", action.name(), "requestId", saved.getId().toString()));
        return saved;
    }

    private void validateActionAllowed(TenantEntity tenant, PlatformTenantLifecycleRequestEntity.Action action) {
        if (action == PlatformTenantLifecycleRequestEntity.Action.SUSPEND
                && tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new InvalidTenantLifecycleRequestException("Tenant is not active");
        }
        if (action == PlatformTenantLifecycleRequestEntity.Action.ACTIVATE
                && tenant.getStatus() != TenantStatus.SUSPENDED) {
            throw new InvalidTenantLifecycleRequestException("Tenant is not suspended");
        }
    }

    private PlatformTenantLifecycleRequestEntity getPending(UUID requestId) {
        PlatformTenantLifecycleRequestEntity request =
                requestRepository.findById(requestId).orElseThrow(() -> new InvalidTenantLifecycleRequestException(
                        "Lifecycle request not found"));
        if (request.getStatus() != PlatformTenantLifecycleRequestEntity.Status.PENDING) {
            throw new InvalidTenantLifecycleRequestException("Lifecycle request is not pending");
        }
        return request;
    }

    private void complete(
            PlatformTenantLifecycleRequestEntity request,
            String approverPrincipal,
            PlatformTenantLifecycleRequestEntity.Status status) {
        request.setStatus(status);
        request.setDecidedByPrincipal(approverPrincipal);
        request.setDecidedAt(Instant.now());
        requestRepository.save(request);
    }

    private static void assertNotSelfApproval(String requestedBy, String approver) {
        if (requestedBy != null && requestedBy.equals(approver)) {
            throw new PlatformTenantLifecycleSelfApprovalException();
        }
    }
}