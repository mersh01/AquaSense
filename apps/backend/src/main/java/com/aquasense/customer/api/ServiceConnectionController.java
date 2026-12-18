package com.aquasense.customer.api;

import com.aquasense.customer.application.ServiceConnectionManagementService;
import com.aquasense.customer.application.ServiceConnectionSiteLocationService;
import com.aquasense.customer.application.ServiceConnectionUpdateResult;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/service-connections")
public class ServiceConnectionController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ServiceConnectionManagementService connectionManagementService;
    private final ServiceConnectionSiteLocationService serviceConnectionSiteLocationService;

    public ServiceConnectionController(
            ServiceConnectionManagementService connectionManagementService,
            ServiceConnectionSiteLocationService serviceConnectionSiteLocationService) {
        this.connectionManagementService = connectionManagementService;
        this.serviceConnectionSiteLocationService = serviceConnectionSiteLocationService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    PagedServiceConnectionResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) UUID organizationUnitId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<ServiceConnectionEntity> result = connectionManagementService.list(
                status,
                customerId,
                organizationUnitId,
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
                request.serviceAddress());
        return ServiceConnectionResponse.from(created);
    }

    @PatchMapping("/{connectionId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.update')")
    UpdateServiceConnectionResponse update(
            @PathVariable UUID connectionId, @Valid @RequestBody UpdateServiceConnectionRequest request) {
        ServiceConnectionUpdateResult result = connectionManagementService.update(
                connectionId, request.status(), request.serviceAddress(), request.notes());
        return UpdateServiceConnectionResponse.from(result);
    }

    @GetMapping("/status-change-requests")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.status.approve')")
    java.util.List<StatusChangeRequestResponse> listPendingStatusChangeRequests() {
        return connectionManagementService.listPendingStatusChangeRequests().stream()
                .map(StatusChangeRequestResponse::from)
                .toList();
    }

    @GetMapping("/{connectionId}/status-change-requests")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.read')")
    java.util.List<StatusChangeRequestResponse> listStatusChangeRequests(@PathVariable UUID connectionId) {
        return connectionManagementService.statusChangeRequests(connectionId).stream()
                .map(StatusChangeRequestResponse::from)
                .toList();
    }

    @PostMapping("/{connectionId}/status-change-requests/{requestId}/approve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.status.approve')")
    StatusChangeRequestResponse approveStatusChangeRequest(
            @PathVariable UUID connectionId, @PathVariable UUID requestId) {
        return StatusChangeRequestResponse.from(
                connectionManagementService.approveStatusChangeRequest(connectionId, requestId));
    }

    @PostMapping("/{connectionId}/status-change-requests/{requestId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('connection.status.approve')")
    StatusChangeRequestResponse rejectStatusChangeRequest(
            @PathVariable UUID connectionId,
            @PathVariable UUID requestId,
            @Valid @RequestBody RejectStatusChangeRequest request) {
        return StatusChangeRequestResponse.from(connectionManagementService.rejectStatusChangeRequest(
                connectionId, requestId, request.reason()));
    }

    public record RejectStatusChangeRequest(@NotBlank @Size(max = 500) String reason) {}

    public record UpdateServiceConnectionResponse(
            ServiceConnectionResponse connection,
            StatusChangeRequestResponse pendingStatusChangeRequest) {
        static UpdateServiceConnectionResponse from(ServiceConnectionUpdateResult result) {
            return new UpdateServiceConnectionResponse(
                    ServiceConnectionResponse.from(result.connection()),
                    result.pendingStatusChangeRequest() != null
                            ? StatusChangeRequestResponse.from(result.pendingStatusChangeRequest())
                            : null);
        }
    }

    public record StatusChangeRequestResponse(
            UUID id,
            UUID connectionId,
            String fromStatus,
            String toStatus,
            String status,
            String notes,
            java.time.Instant requestedAt,
            java.time.Instant decidedAt,
            String decisionReason) {
        static StatusChangeRequestResponse from(ServiceConnectionStatusChangeRequestEntity entity) {
            return new StatusChangeRequestResponse(
                    entity.getId(),
                    entity.getConnectionId(),
                    entity.getFromStatus(),
                    entity.getToStatus(),
                    entity.getStatus(),
                    entity.getNotes(),
                    entity.getRequestedAt(),
                    entity.getDecidedAt(),
                    entity.getDecisionReason());
        }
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
            @Size(max = 2000) String serviceAddress) {
    }

    public record ServiceConnectionResponse(
            UUID id,
            UUID customerId,
            UUID accountId,
            UUID organizationUnitId,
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