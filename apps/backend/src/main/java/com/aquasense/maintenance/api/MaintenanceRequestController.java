package com.aquasense.maintenance.api;

import com.aquasense.maintenance.application.MaintenanceRequestManagementService;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/maintenance/requests")
public class MaintenanceRequestController {

    private static final int MAX_PAGE_SIZE = 100;

    private final MaintenanceRequestManagementService maintenanceRequestManagementService;

    public MaintenanceRequestController(MaintenanceRequestManagementService maintenanceRequestManagementService) {
        this.maintenanceRequestManagementService = maintenanceRequestManagementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.request.read\")")
    PagedMaintenanceRequestsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) UUID deviceId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<MaintenanceRequestEntity> result = maintenanceRequestManagementService.search(
                status, serviceConnectionId, deviceId, PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return PagedMaintenanceRequestsResponse.from(result);
    }

    @GetMapping("/{requestId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.request.read\")")
    MaintenanceRequestResponse get(@PathVariable UUID requestId) {
        return MaintenanceRequestResponse.from(maintenanceRequestManagementService.get(requestId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.request.create\")")
    MaintenanceRequestResponse create(@Valid @RequestBody CreateMaintenanceRequest request) {
        return MaintenanceRequestResponse.from(maintenanceRequestManagementService.create(
                request.deviceId(),
                request.serviceConnectionId(),
                request.organizationUnitId(),
                request.issueType(),
                request.description(),
                request.priority()));
    }

    @PatchMapping("/{requestId}/status")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.request.manage\")")
    MaintenanceRequestResponse updateStatus(
            @PathVariable UUID requestId, @Valid @RequestBody UpdateMaintenanceRequestStatusRequest request) {
        return MaintenanceRequestResponse.from(
                maintenanceRequestManagementService.updateStatus(requestId, request.status()));
    }

    public record CreateMaintenanceRequest(
            UUID deviceId,
            UUID serviceConnectionId,
            UUID organizationUnitId,
            @NotBlank @Size(max = 100) String issueType,
            @NotBlank @Size(max = 4000) String description,
            @Pattern(regexp = "LOW|NORMAL|HIGH|URGENT") String priority) {}

    public record UpdateMaintenanceRequestStatusRequest(
            @Pattern(regexp = "OPEN|IN_PROGRESS|RESOLVED|CANCELLED") String status) {}

    public record MaintenanceRequestResponse(
            UUID id,
            UUID deviceId,
            UUID serviceConnectionId,
            UUID reportedBy,
            String issueType,
            String description,
            String priority,
            String status,
            Instant createdAt,
            Instant updatedAt) {

        static MaintenanceRequestResponse from(MaintenanceRequestEntity entity) {
            return new MaintenanceRequestResponse(
                    entity.getId(),
                    entity.getDeviceId(),
                    entity.getServiceConnectionId(),
                    entity.getReportedBy(),
                    entity.getIssueType(),
                    entity.getDescription(),
                    entity.getPriority(),
                    entity.getStatus(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt());
        }
    }

    public record PagedMaintenanceRequestsResponse(
            java.util.List<MaintenanceRequestResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedMaintenanceRequestsResponse from(Page<MaintenanceRequestEntity> page) {
            return new PagedMaintenanceRequestsResponse(
                    page.getContent().stream().map(MaintenanceRequestResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}