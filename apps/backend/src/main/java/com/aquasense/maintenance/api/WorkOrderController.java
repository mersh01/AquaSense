package com.aquasense.maintenance.api;

import com.aquasense.maintenance.application.TechnicianAssignmentService;
import com.aquasense.maintenance.application.WorkOrderSiteLocationService;
import com.aquasense.maintenance.application.WorkOrderManagementService;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderStatusHistoryEntity;
import jakarta.validation.Valid;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/maintenance/work-orders")
public class WorkOrderController {

    private static final int MAX_PAGE_SIZE = 100;

    private final WorkOrderManagementService workOrderManagementService;
    private final WorkOrderSiteLocationService workOrderSiteLocationService;
    private final TechnicianAssignmentService technicianAssignmentService;

    public WorkOrderController(
            WorkOrderManagementService workOrderManagementService,
            WorkOrderSiteLocationService workOrderSiteLocationService,
            TechnicianAssignmentService technicianAssignmentService) {
        this.workOrderManagementService = workOrderManagementService;
        this.workOrderSiteLocationService = workOrderSiteLocationService;
        this.technicianAssignmentService = technicianAssignmentService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.read\")")
    PagedWorkOrdersResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID assignedTo,
            @RequestParam(required = false) UUID organizationUnitId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<WorkOrderEntity> result = workOrderManagementService.search(
                status, assignedTo, organizationUnitId, PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return PagedWorkOrdersResponse.from(result);
    }

    @GetMapping("/{workOrderId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.read\")")
    WorkOrderResponse get(@PathVariable UUID workOrderId) {
        return WorkOrderResponse.from(workOrderManagementService.get(workOrderId));
    }

    @GetMapping("/assignable-technicians")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.manage\")")
    List<AssignableTechnicianResponse> assignableTechnicians(@RequestParam UUID organizationUnitId) {
        return technicianAssignmentService.listAssignableTechnicians(organizationUnitId).stream()
                .map(AssignableTechnicianResponse::from)
                .toList();
    }

    @GetMapping("/{workOrderId}/status-history")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.read\")")
    List<WorkOrderStatusHistoryResponse> statusHistory(@PathVariable UUID workOrderId) {
        return workOrderManagementService.statusHistory(workOrderId).stream()
                .map(WorkOrderStatusHistoryResponse::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.manage\")")
    WorkOrderResponse create(@Valid @RequestBody CreateWorkOrderRequest request) {
        return WorkOrderResponse.from(workOrderManagementService.create(
                request.maintenanceRequestId(),
                request.organizationUnitId(),
                request.assignedTo(),
                request.scheduledAt(),
                request.notes()));
    }

    @PatchMapping("/{workOrderId}/status")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.manage\")")
    WorkOrderResponse updateStatus(
            @PathVariable UUID workOrderId, @Valid @RequestBody UpdateWorkOrderStatusRequest request) {
        return WorkOrderResponse.from(
                workOrderManagementService.updateStatus(workOrderId, request.status(), request.notes()));
    }

    @PatchMapping("/{workOrderId}/assignment")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.manage\")")
    WorkOrderResponse assignTechnician(
            @PathVariable UUID workOrderId, @Valid @RequestBody AssignWorkOrderTechnicianRequest request) {
        return WorkOrderResponse.from(workOrderManagementService.assignTechnician(
                workOrderId, request.assignedTo(), request.scheduledAt(), request.notes()));
    }

    @PatchMapping("/{workOrderId}/site-location")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.manage\")")
    WorkOrderResponse updateSiteLocation(
            @PathVariable UUID workOrderId, @Valid @RequestBody UpdateSiteLocationRequest request) {
        workOrderSiteLocationService.updateSiteLocation(
                workOrderId,
                request.latitude(),
                request.longitude(),
                request.locationSource(),
                request.accuracyMeters());
        return WorkOrderResponse.from(workOrderManagementService.get(workOrderId));
    }

    public record UpdateSiteLocationRequest(
            @NotNull BigDecimal latitude,
            @NotNull BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {}

    public record CreateWorkOrderRequest(
            @NotNull UUID maintenanceRequestId,
            UUID organizationUnitId,
            UUID assignedTo,
            Instant scheduledAt,
            @Size(max = 4000) String notes) {}

    public record UpdateWorkOrderStatusRequest(
            @Pattern(regexp = "SCHEDULED|ASSIGNED|IN_PROGRESS|COMPLETED|CANCELLED") String status,
            @Size(max = 2000) String notes) {}

    public record AssignWorkOrderTechnicianRequest(
            @NotNull UUID assignedTo, Instant scheduledAt, @Size(max = 2000) String notes) {}

    public record AssignableTechnicianResponse(
            UUID userId, String fullName, String email, long openWorkOrderCount) {

        static AssignableTechnicianResponse from(TechnicianAssignmentService.AssignableTechnicianView view) {
            return new AssignableTechnicianResponse(
                    view.userId(), view.fullName(), view.email(), view.openWorkOrderCount());
        }
    }

    public record WorkOrderResponse(
            UUID id,
            UUID maintenanceRequestId,
            UUID assignedTo,
            UUID organizationUnitId,
            String status,
            Instant scheduledAt,
            Instant completedAt,
            String notes,
            BigDecimal siteLatitude,
            BigDecimal siteLongitude,
            String siteLocationSource,
            BigDecimal siteLocationAccuracyMeters,
            Instant createdAt,
            Instant updatedAt) {

        static WorkOrderResponse from(WorkOrderEntity entity) {
            return new WorkOrderResponse(
                    entity.getId(),
                    entity.getMaintenanceRequestId(),
                    entity.getAssignedTo(),
                    entity.getOrganizationUnitId(),
                    entity.getStatus(),
                    entity.getScheduledAt(),
                    entity.getCompletedAt(),
                    entity.getNotes(),
                    entity.getSiteLatitude(),
                    entity.getSiteLongitude(),
                    entity.getSiteLocationSource(),
                    entity.getSiteLocationAccuracyMeters(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt());
        }
    }

    public record WorkOrderStatusHistoryResponse(
            UUID id, String fromStatus, String toStatus, UUID changedBy, Instant changedAt, String notes) {

        static WorkOrderStatusHistoryResponse from(WorkOrderStatusHistoryEntity entity) {
            return new WorkOrderStatusHistoryResponse(
                    entity.getId(),
                    entity.getFromStatus(),
                    entity.getToStatus(),
                    entity.getChangedBy(),
                    entity.getChangedAt(),
                    entity.getNotes());
        }
    }

    public record PagedWorkOrdersResponse(
            java.util.List<WorkOrderResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedWorkOrdersResponse from(Page<WorkOrderEntity> page) {
            return new PagedWorkOrdersResponse(
                    page.getContent().stream().map(WorkOrderResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}