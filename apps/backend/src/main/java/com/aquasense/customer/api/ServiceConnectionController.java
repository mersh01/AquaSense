package com.aquasense.customer.api;

import com.aquasense.customer.application.ServiceConnectionAssignmentService;
import com.aquasense.customer.application.ServiceConnectionManagementService;
import com.aquasense.customer.application.ServiceConnectionSiteLocationService;
import com.aquasense.customer.application.ServiceConnectionUpdateResult;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionOrganizationAssignmentHistoryEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionServiceAreaAssignmentHistoryEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionStatusChangeRequestEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionStatusHistoryEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/service-connections")
public class ServiceConnectionController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ServiceConnectionManagementService connectionManagementService;
    private final ServiceConnectionSiteLocationService serviceConnectionSiteLocationService;
    private final ServiceConnectionAssignmentService assignmentService;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final ServiceBoundaryQueryApi serviceBoundaryQueryApi;

    public ServiceConnectionController(
            ServiceConnectionManagementService connectionManagementService,
            ServiceConnectionSiteLocationService serviceConnectionSiteLocationService,
            ServiceConnectionAssignmentService assignmentService,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            OrganizationHierarchyApi organizationHierarchyApi,
            ServiceBoundaryQueryApi serviceBoundaryQueryApi) {
        this.connectionManagementService = connectionManagementService;
        this.serviceConnectionSiteLocationService = serviceConnectionSiteLocationService;
        this.assignmentService = assignmentService;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.serviceBoundaryQueryApi = serviceBoundaryQueryApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    PagedServiceConnectionResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) UUID organizationUnitId,
            @RequestParam(required = false) String q) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<ServiceConnectionEntity> result = connectionManagementService.list(
                status,
                customerId,
                organizationUnitId,
                q,
                PageRequest.of(page, safeSize, Sort.by("connectionNumber").ascending()));
        return PagedServiceConnectionResponse.from(result);
    }

    @GetMapping("/{connectionId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    ServiceConnectionResponse get(@PathVariable UUID connectionId) {
        return ServiceConnectionResponse.from(connectionManagementService.get(connectionId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.create')")
    ServiceConnectionResponse create(@Valid @RequestBody CreateServiceConnectionRequest request) {
        ServiceConnectionEntity created = connectionManagementService.create(
                request.customerId(),
                request.accountId(),
                request.organizationUnitId(),
                request.connectionNumber(),
                request.serviceType(),
                request.serviceAddress(),
                request.serviceLatitude(),
                request.serviceLongitude(),
                request.serviceLocationSource(),
                request.serviceLocationAccuracyMeters());
        return ServiceConnectionResponse.from(created);
    }

    @PatchMapping("/{connectionId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.update')")
    UpdateServiceConnectionResponse update(
            @PathVariable UUID connectionId, @Valid @RequestBody UpdateServiceConnectionRequest request) {
        ServiceConnectionUpdateResult result = connectionManagementService.update(
                connectionId, request.status(), request.serviceAddress(), request.notes());
        StatusChangeRequestResponse pending = result.pendingStatusChangeRequest() == null
                ? null
                : labeledStatusRequests(List.of(result.pendingStatusChangeRequest())).getFirst();
        return new UpdateServiceConnectionResponse(ServiceConnectionResponse.from(result.connection()), pending);
    }

    @GetMapping("/status-change-requests")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.status.approve')")
    java.util.List<StatusChangeRequestResponse> listPendingStatusChangeRequests() {
        return labeledStatusRequests(connectionManagementService.listPendingStatusChangeRequests());
    }

    @GetMapping("/{connectionId}/status-change-requests")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    java.util.List<StatusChangeRequestResponse> listStatusChangeRequests(@PathVariable UUID connectionId) {
        return labeledStatusRequests(connectionManagementService.statusChangeRequests(connectionId));
    }

    @PostMapping("/{connectionId}/status-change-requests/{requestId}/approve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.status.approve')")
    StatusChangeRequestResponse approveStatusChangeRequest(
            @PathVariable UUID connectionId, @PathVariable UUID requestId) {
        return labeledStatusRequests(List.of(
                connectionManagementService.approveStatusChangeRequest(connectionId, requestId))).getFirst();
    }

    @PostMapping("/{connectionId}/status-change-requests/{requestId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.status.approve')")
    StatusChangeRequestResponse rejectStatusChangeRequest(
            @PathVariable UUID connectionId,
            @PathVariable UUID requestId,
            @Valid @RequestBody RejectStatusChangeRequest request) {
        return labeledStatusRequests(List.of(connectionManagementService.rejectStatusChangeRequest(
                connectionId, requestId, request.reason()))).getFirst();
    }

    public record RejectStatusChangeRequest(@NotBlank @Size(max = 500) String reason) {}

    public record UpdateServiceConnectionResponse(
            ServiceConnectionResponse connection,
            StatusChangeRequestResponse pendingStatusChangeRequest) {}

    public record StatusChangeRequestResponse(
            UUID id,
            UUID connectionId,
            String fromStatus,
            String toStatus,
            String status,
            String notes,
            java.time.Instant requestedAt,
            java.time.Instant decidedAt,
            String decisionReason,
            String connectionNumber) {
        static StatusChangeRequestResponse from(ServiceConnectionStatusChangeRequestEntity entity, String connectionNumber) {
            return new StatusChangeRequestResponse(
                    entity.getId(),
                    entity.getConnectionId(),
                    entity.getFromStatus(),
                    entity.getToStatus(),
                    entity.getStatus(),
                    entity.getNotes(),
                    entity.getRequestedAt(),
                    entity.getDecidedAt(),
                    entity.getDecisionReason(),
                    connectionNumber);
        }
    }

    private List<StatusChangeRequestResponse> labeledStatusRequests(
            List<ServiceConnectionStatusChangeRequestEntity> requests) {
        Map<UUID, String> numbers = serviceConnectionQueryApi.connectionNumbers(
                TenantContext.requireTenantId(),
                requests.stream().map(ServiceConnectionStatusChangeRequestEntity::getConnectionId).toList());
        return requests.stream()
                .map(entity -> StatusChangeRequestResponse.from(entity, numbers.get(entity.getConnectionId())))
                .toList();
    }

    @PatchMapping("/{connectionId}/service-location")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.update')")
    ServiceConnectionResponse updateServiceLocation(
            @PathVariable UUID connectionId, @Valid @RequestBody UpdateServiceLocationRequest request) {
        serviceConnectionSiteLocationService.updateServiceLocation(
                connectionId,
                request.latitude(),
                request.longitude(),
                request.locationSource(),
                request.accuracyMeters());
        return ServiceConnectionResponse.from(connectionManagementService.get(connectionId));
    }

    public record UpdateServiceLocationRequest(
            @NotNull BigDecimal latitude,
            @NotNull BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {}

    @GetMapping("/{connectionId}/status-history")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    java.util.List<ConnectionStatusHistoryResponse> statusHistory(@PathVariable UUID connectionId) {
        return connectionManagementService.statusHistory(connectionId).stream()
                .map(ConnectionStatusHistoryResponse::from)
                .toList();
    }

    @GetMapping("/{connectionId}/organization-assignment-history")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    java.util.List<OrganizationAssignmentHistoryResponse> organizationAssignmentHistory(
            @PathVariable UUID connectionId) {
        var history = assignmentService.listOrganizationAssignmentHistory(connectionId);
        Map<UUID, String> names = organizationHierarchyApi.unitNames(
                TenantContext.requireTenantId(),
                history.stream().map(ServiceConnectionOrganizationAssignmentHistoryEntity::getOrganizationUnitId).toList());
        return history.stream()
                .map(entity -> OrganizationAssignmentHistoryResponse.from(entity, names.get(entity.getOrganizationUnitId())))
                .toList();
    }

    @GetMapping("/{connectionId}/service-area-assignment-history")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    java.util.List<ServiceAreaAssignmentHistoryResponse> serviceAreaAssignmentHistory(
            @PathVariable UUID connectionId) {
        var history = assignmentService.listServiceAreaAssignmentHistory(connectionId);
        Map<UUID, String> names = serviceBoundaryQueryApi.boundaryNames(
                TenantContext.requireTenantId(),
                history.stream()
                        .map(ServiceConnectionServiceAreaAssignmentHistoryEntity::getServiceBoundaryId)
                        .filter(Objects::nonNull)
                        .toList());
        return history.stream()
                .map(entity -> ServiceAreaAssignmentHistoryResponse.from(
                        entity, entity.getServiceBoundaryId() == null ? null : names.get(entity.getServiceBoundaryId())))
                .toList();
    }

    @GetMapping("/{connectionId}/assignments/at")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    AssignmentSnapshotResponse assignmentsAt(
            @PathVariable UUID connectionId, @RequestParam Instant effectiveAt) {
        return AssignmentSnapshotResponse.from(
                assignmentService.resolveAssignmentsAt(connectionId, effectiveAt));
    }

    @PostMapping("/{connectionId}/organization-transfers")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.update')")
    ServiceConnectionResponse transferOrganizationUnit(
            @PathVariable UUID connectionId,
            @Valid @RequestBody TransferOrganizationAssignmentRequest request) {
        return ServiceConnectionResponse.from(assignmentService.transferOrganizationUnit(
                connectionId, request.targetOrganizationUnitId(), request.effectiveFrom(), request.reason()));
    }

    @PostMapping("/{connectionId}/service-area-assignments")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.update')")
    ServiceConnectionResponse assignServiceArea(
            @PathVariable UUID connectionId, @Valid @RequestBody AssignServiceAreaRequest request) {
        return ServiceConnectionResponse.from(assignmentService.assignServiceArea(
                connectionId, request.serviceBoundaryId(), request.effectiveFrom(), request.reason()));
    }

    public record TransferOrganizationAssignmentRequest(
            @NotNull UUID targetOrganizationUnitId,
            @NotNull Instant effectiveFrom,
            @Size(max = 500) String reason) {}

    public record AssignServiceAreaRequest(
            UUID serviceBoundaryId, @NotNull Instant effectiveFrom, @Size(max = 500) String reason) {}

    public record OrganizationAssignmentHistoryResponse(
            UUID id,
            UUID organizationUnitId,
            Instant effectiveFrom,
            Instant effectiveUntil,
            String assignmentReason,
            UUID assignedByUserId,
            String organizationUnitName) {
        static OrganizationAssignmentHistoryResponse from(
                ServiceConnectionOrganizationAssignmentHistoryEntity entity, String organizationUnitName) {
            return new OrganizationAssignmentHistoryResponse(
                    entity.getId(),
                    entity.getOrganizationUnitId(),
                    entity.getEffectiveFrom(),
                    entity.getEffectiveUntil(),
                    entity.getAssignmentReason(),
                    entity.getAssignedByUserId(),
                    organizationUnitName);
        }
    }

    public record ServiceAreaAssignmentHistoryResponse(
            UUID id,
            UUID serviceBoundaryId,
            Instant effectiveFrom,
            Instant effectiveUntil,
            String assignmentReason,
            UUID assignedByUserId,
            String serviceBoundaryName) {
        static ServiceAreaAssignmentHistoryResponse from(
                ServiceConnectionServiceAreaAssignmentHistoryEntity entity, String serviceBoundaryName) {
            return new ServiceAreaAssignmentHistoryResponse(
                    entity.getId(),
                    entity.getServiceBoundaryId(),
                    entity.getEffectiveFrom(),
                    entity.getEffectiveUntil(),
                    entity.getAssignmentReason(),
                    entity.getAssignedByUserId(),
                    serviceBoundaryName);
        }
    }

    public record AssignmentSnapshotResponse(
            UUID connectionId, Instant effectiveAt, UUID organizationUnitId, UUID serviceBoundaryId) {
        static AssignmentSnapshotResponse from(ServiceConnectionAssignmentService.AssignmentSnapshot snapshot) {
            return new AssignmentSnapshotResponse(
                    snapshot.connectionId(),
                    snapshot.effectiveAt(),
                    snapshot.organizationUnitId(),
                    snapshot.serviceBoundaryId());
        }
    }

    public record UpdateServiceConnectionRequest(
            @Pattern(regexp = "PENDING|ACTIVE|SUSPENDED|DISCONNECTED|CLOSED") String status,
            @Size(max = 2000) String serviceAddress,
            @Size(max = 500) String notes) {
    }

    public record ConnectionStatusHistoryResponse(
            UUID id,
            String fromStatus,
            String toStatus,
            java.time.Instant changedAt,
            String notes) {
        static ConnectionStatusHistoryResponse from(ServiceConnectionStatusHistoryEntity entity) {
            return new ConnectionStatusHistoryResponse(
                    entity.getId(),
                    entity.getFromStatus(),
                    entity.getToStatus(),
                    entity.getChangedAt(),
                    entity.getNotes());
        }
    }

    public record CreateServiceConnectionRequest(
            @NotNull UUID customerId,
            @NotNull UUID accountId,
            @NotNull UUID organizationUnitId,
            @NotBlank @Size(max = 100) String connectionNumber,
            @NotBlank @Pattern(regexp = "POTABLE_WATER|SEWER|COMBINED") String serviceType,
            @Size(max = 2000) String serviceAddress,
            BigDecimal serviceLatitude,
            BigDecimal serviceLongitude,
            @Size(max = 50) String serviceLocationSource,
            BigDecimal serviceLocationAccuracyMeters) {
    }

    public record ServiceConnectionResponse(
            UUID id,
            UUID customerId,
            UUID accountId,
            UUID organizationUnitId,
            UUID serviceBoundaryId,
            String connectionNumber,
            String serviceType,
            String status,
            String serviceAddress,
            BigDecimal serviceLatitude,
            BigDecimal serviceLongitude,
            String serviceLocationSource,
            BigDecimal serviceLocationAccuracyMeters) {
        static ServiceConnectionResponse from(ServiceConnectionEntity entity) {
            return new ServiceConnectionResponse(
                    entity.getId(),
                    entity.getCustomerId(),
                    entity.getAccountId(),
                    entity.getOrganizationUnitId(),
                    entity.getServiceBoundaryId(),
                    entity.getConnectionNumber(),
                    entity.getServiceType(),
                    entity.getStatus(),
                    entity.getServiceAddress(),
                    entity.getServiceLatitude(),
                    entity.getServiceLongitude(),
                    entity.getServiceLocationSource(),
                    entity.getServiceLocationAccuracyMeters());
        }
    }

    public record PagedServiceConnectionResponse(
            java.util.List<ServiceConnectionResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {
        static PagedServiceConnectionResponse from(Page<ServiceConnectionEntity> page) {
            return new PagedServiceConnectionResponse(
                    page.getContent().stream().map(ServiceConnectionResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}