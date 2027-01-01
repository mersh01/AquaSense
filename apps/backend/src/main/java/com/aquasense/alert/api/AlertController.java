package com.aquasense.alert.api;

import com.aquasense.alert.application.AlertManagementService;
import com.aquasense.alert.infrastructure.AlertEntity;
import com.aquasense.alert.infrastructure.AlertHistoryEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {

    private static final int MAX_PAGE_SIZE = 50;

    private final AlertManagementService alertManagementService;

    public AlertController(AlertManagementService alertManagementService) {
        this.alertManagementService = alertManagementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.read\")")
    PagedAlertsResponse list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) UUID organizationUnitId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<AlertEntity> result = alertManagementService.list(
                status,
                severity,
                organizationUnitId,
                PageRequest.of(page, safeSize, Sort.by("lastOccurredAt").descending()));
        Map<UUID, String> sourceLabels = alertManagementService.sourceLabels(result.getContent());
        return new PagedAlertsResponse(
                result.getContent().stream()
                        .map(alert -> localized(alert, sourceLabels.get(alert.getId())))
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @GetMapping("/{alertId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.read\")")
    AlertResponse get(@PathVariable UUID alertId) {
        var alert = alertManagementService.get(alertId);
        return localized(alert, alertManagementService.sourceLabels(List.of(alert)).get(alert.getId()));
    }

    @GetMapping("/{alertId}/history")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.read\")")
    List<AlertHistoryResponse> history(@PathVariable UUID alertId) {
        return alertManagementService.getHistory(alertId).stream()
                .map(AlertHistoryResponse::from)
                .toList();
    }

    @PostMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.create\")")
    ResponseEntity<AlertResponse> raise(@Valid @RequestBody RaiseAlertRequest request) {
        AlertManagementService.AlertTarget target = alertManagementService.resolveRaiseTarget(
                request.organizationUnitId(),
                request.deviceId(),
                request.serviceConnectionId(),
                request.sourceType(),
                request.sourceId());
        AlertManagementService.RaiseResult result = alertManagementService.raiseOrDeduplicateEntity(
                target.organizationUnitId(),
                request.alertType(),
                request.severity(),
                request.dedupeKey(),
                request.title(),
                request.description(),
                target.sourceType(),
                target.sourceId());
        HttpStatus status = result.deduplicated() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(localized(
                result.alert(),
                alertManagementService.sourceLabels(List.of(result.alert())).get(result.alert().getId())));
    }

    @PostMapping("/{alertId}/assign")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.manage\")")
    AlertResponse assign(@PathVariable UUID alertId, @Valid @RequestBody AssignAlertRequest request) {
        return labeled(alertManagementService.assign(alertId, request.assignedToUserId(), request.notes()));
    }

    @PostMapping("/{alertId}/acknowledge")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.manage\")")
    AlertResponse acknowledge(
            @PathVariable UUID alertId, @RequestBody(required = false) AlertActionNotesRequest request) {
        return labeled(alertManagementService.acknowledge(alertId, request != null ? request.notes() : null));
    }

    @PostMapping("/{alertId}/escalate")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.manage\")")
    AlertResponse escalate(
            @PathVariable UUID alertId, @RequestBody(required = false) AlertActionNotesRequest request) {
        return labeled(alertManagementService.escalate(alertId, request != null ? request.notes() : null));
    }

    @PostMapping("/{alertId}/resolve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"alert.manage\")")
    AlertResponse resolve(@PathVariable UUID alertId, @Valid @RequestBody ResolveAlertRequest request) {
        return labeled(alertManagementService.resolve(alertId, request.resolutionNotes()));
    }

    private AlertResponse labeled(AlertEntity alert) {
        return localized(alert, alertManagementService.sourceLabels(List.of(alert)).get(alert.getId()));
    }

    private AlertResponse localized(AlertEntity alert, String sourceLabel) {
        AlertManagementService.LocalizedAlert text = alertManagementService.localize(alert);
        return AlertResponse.from(alert, sourceLabel, text.title(), text.description());
    }

    public record RaiseAlertRequest(
            UUID organizationUnitId,
            UUID deviceId,
            UUID serviceConnectionId,
            @NotBlank @Size(max = 60) String alertType,
            @NotBlank @Pattern(regexp = "LOW|MEDIUM|HIGH|CRITICAL") String severity,
            @Size(max = 200) String dedupeKey,
            @NotBlank @Size(max = 200) String title,
            String description,
            @Size(max = 50) String sourceType,
            UUID sourceId) {}

    public record AssignAlertRequest(@NotNull UUID assignedToUserId, String notes) {}

    public record AlertActionNotesRequest(String notes) {}

    public record ResolveAlertRequest(@NotBlank String resolutionNotes) {}

    public record AlertResponse(
            UUID id,
            UUID organizationUnitId,
            String alertType,
            String severity,
            String status,
            String dedupeKey,
            String title,
            String description,
            String sourceType,
            UUID sourceId,
            String sourceLabel,
            UUID assignedToUserId,
            UUID acknowledgedBy,
            Instant acknowledgedAt,
            Instant escalatedAt,
            UUID resolvedBy,
            Instant resolvedAt,
            String resolutionNotes,
            int occurrenceCount,
            Instant firstOccurredAt,
            Instant lastOccurredAt,
            Instant createdAt) {
        static AlertResponse from(AlertEntity e) {
            return from(e, null);
        }

        static AlertResponse from(AlertEntity e, String sourceLabel) {
            return from(e, sourceLabel, e.getTitle(), e.getDescription());
        }

        static AlertResponse from(AlertEntity e, String sourceLabel, String title, String description) {
            return new AlertResponse(
                    e.getId(),
                    e.getOrganizationUnitId(),
                    e.getAlertType(),
                    e.getSeverity(),
                    e.getStatus(),
                    e.getDedupeKey(),
                    title,
                    description,
                    e.getSourceType(),
                    e.getSourceId(),
                    sourceLabel,
                    e.getAssignedToUserId(),
                    e.getAcknowledgedBy(),
                    e.getAcknowledgedAt(),
                    e.getEscalatedAt(),
                    e.getResolvedBy(),
                    e.getResolvedAt(),
                    e.getResolutionNotes(),
                    e.getOccurrenceCount(),
                    e.getFirstOccurredAt(),
                    e.getLastOccurredAt(),
                    e.getCreatedAt());
        }
    }

    public record AlertHistoryResponse(
            UUID id,
            String action,
            String fromStatus,
            String toStatus,
            UUID actorUserId,
            String notes,
            Instant createdAt) {
        static AlertHistoryResponse from(AlertHistoryEntity h) {
            return new AlertHistoryResponse(
                    h.getId(),
                    h.getAction(),
                    h.getFromStatus(),
                    h.getToStatus(),
                    h.getActorUserId(),
                    h.getNotes(),
                    h.getCreatedAt());
        }
    }

    public record PagedAlertsResponse(
            List<AlertResponse> content, int page, int size, long totalElements, int totalPages) {}
}
