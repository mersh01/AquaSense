package com.aquasense.maintenance.api;

import com.aquasense.maintenance.application.PreventiveMaintenanceScheduleService;
import com.aquasense.maintenance.infrastructure.PreventiveMaintenanceScheduleEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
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
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/maintenance/preventive-schedules")
public class PreventiveMaintenanceScheduleController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PreventiveMaintenanceScheduleService scheduleService;

    public PreventiveMaintenanceScheduleController(PreventiveMaintenanceScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.schedule.read\")")
    PagedSchedulesResponse list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<PreventiveMaintenanceScheduleEntity> result = scheduleService.list(
                PageRequest.of(page, safeSize, Sort.by("nextDueAt").ascending()));
        return PagedSchedulesResponse.from(result);
    }

    @GetMapping("/overdue-report")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.schedule.read\")")
    DueReportResponse overdueReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant asOf,
            @RequestParam(required = false) UUID organizationUnitId) {
        Instant effectiveAsOf = asOf != null ? asOf : Instant.now();
        List<ScheduleResponse> items = scheduleService.overdueReport(effectiveAsOf, organizationUnitId).stream()
                .map(ScheduleResponse::from)
                .toList();
        return new DueReportResponse(effectiveAsOf, items);
    }

    @GetMapping("/due-tasks")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.schedule.read\")")
    DueReportResponse actionableDueTasks(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant asOf,
            @RequestParam(required = false) UUID organizationUnitId) {
        Instant effectiveAsOf = asOf != null ? asOf : Instant.now();
        List<ScheduleResponse> items = scheduleService.actionableDueTasks(effectiveAsOf, organizationUnitId).stream()
                .map(ScheduleResponse::from)
                .toList();
        return new DueReportResponse(effectiveAsOf, items);
    }

    @GetMapping("/{scheduleId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.schedule.read\")")
    ScheduleResponse get(@PathVariable UUID scheduleId) {
        return ScheduleResponse.from(scheduleService.get(scheduleId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.schedule.manage\")")
    ScheduleResponse create(@Valid @RequestBody CreateScheduleRequest request) {
        return ScheduleResponse.from(scheduleService.create(
                request.deviceId(),
                request.serviceConnectionId(),
                request.organizationUnitId(),
                request.title(),
                request.description(),
                request.intervalDays(),
                request.firstDueAt()));
    }

    @PostMapping("/{scheduleId}/generate-work-order")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.schedule.manage\")")
    WorkOrderSummaryResponse generateWorkOrder(@PathVariable UUID scheduleId) {
        WorkOrderEntity workOrder = scheduleService.generateWorkOrder(scheduleId);
        return WorkOrderSummaryResponse.from(workOrder);
    }

    @PatchMapping("/{scheduleId}/status")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.schedule.manage\")")
    ScheduleResponse updateStatus(
            @PathVariable UUID scheduleId, @Valid @RequestBody UpdateScheduleStatusRequest request) {
        return ScheduleResponse.from(scheduleService.updateStatus(scheduleId, request.status()));
    }

    public record UpdateScheduleStatusRequest(@NotBlank String status) {}

    public record CreateScheduleRequest(
            UUID deviceId,
            UUID serviceConnectionId,
            UUID organizationUnitId,
            @NotBlank String title,
            String description,
            @Min(1) int intervalDays,
            @NotNull Instant firstDueAt) {}

    public record ScheduleResponse(
            UUID id,
            UUID organizationUnitId,
            UUID deviceId,
            UUID serviceConnectionId,
            String title,
            String description,
            int intervalDays,
            Instant nextDueAt,
            Instant lastCompletedAt,
            UUID openWorkOrderId,
            String status,
            Instant createdAt) {

        static ScheduleResponse from(PreventiveMaintenanceScheduleEntity entity) {
            return new ScheduleResponse(
                    entity.getId(),
                    entity.getOrganizationUnitId(),
                    entity.getDeviceId(),
                    entity.getServiceConnectionId(),
                    entity.getTitle(),
                    entity.getDescription(),
                    entity.getIntervalDays(),
                    entity.getNextDueAt(),
                    entity.getLastCompletedAt(),
                    entity.getOpenWorkOrderId(),
                    entity.getStatus(),
                    entity.getCreatedAt());
        }
    }

    public record DueReportResponse(Instant asOf, List<ScheduleResponse> schedules) {}

    public record WorkOrderSummaryResponse(UUID id, UUID maintenanceRequestId, String status, Instant scheduledAt) {

        static WorkOrderSummaryResponse from(WorkOrderEntity entity) {
            return new WorkOrderSummaryResponse(
                    entity.getId(),
                    entity.getMaintenanceRequestId(),
                    entity.getStatus(),
                    entity.getScheduledAt());
        }
    }

    public record PagedSchedulesResponse(
            List<ScheduleResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedSchedulesResponse from(Page<PreventiveMaintenanceScheduleEntity> page) {
            return new PagedSchedulesResponse(
                    page.getContent().stream().map(ScheduleResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}