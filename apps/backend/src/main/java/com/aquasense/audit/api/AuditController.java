package com.aquasense.audit.api;

import com.aquasense.audit.application.AuditLogQueryService;
import com.aquasense.audit.application.AuditRecordingService;
import com.aquasense.audit.infrastructure.AuditLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {

    private static final int MAX_PAGE_SIZE = 50;

    private final AuditRecordingService auditRecordingService;
    private final AuditLogQueryService auditLogQueryService;

    public AuditController(AuditRecordingService auditRecordingService, AuditLogQueryService auditLogQueryService) {
        this.auditRecordingService = auditRecordingService;
        this.auditLogQueryService = auditLogQueryService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"audit.log.read\")")
    PagedAuditLogsResponse list(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<AuditLogEntity> result = auditRecordingService.searchForCurrentTenant(
                action,
                resourceType,
                from,
                to,
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return new PagedAuditLogsResponse(
                result.getContent().stream().map(row -> AuditLogResponse.from(row, auditLogQueryService)).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @GetMapping("/filter-options")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"audit.log.read\")")
    AuditFilterOptionsResponse filterOptions() {
        return new AuditFilterOptionsResponse(
                auditRecordingService.distinctActionsForCurrentTenant(),
                auditRecordingService.distinctResourceTypesForCurrentTenant());
    }

    @GetMapping("/export")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"audit.log.read\")")
    ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        List<AuditLogEntity> rows =
                auditRecordingService.exportForCurrentTenant(action, resourceType, from, to);
        StringBuilder csv = new StringBuilder(
                "id,tenantId,actorUserId,action,resourceType,resourceId,createdAt,resourceLabel\n");
        for (AuditLogEntity row : rows) {
            csv.append(csvCell(row.getId()))
                    .append(',')
                    .append(csvCell(row.getTenantId()))
                    .append(',')
                    .append(csvCell(row.getActorUserId()))
                    .append(',')
                    .append(csvCell(row.getAction()))
                    .append(',')
                    .append(csvCell(row.getResourceType()))
                    .append(',')
                    .append(csvCell(row.getResourceId()))
                    .append(',')
                    .append(csvCell(row.getCreatedAt()))
                    .append(',')
                    .append(csvCell(auditLogQueryService.resourceLabel(row)))
                    .append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit-logs.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    public record AuditLogResponse(
            UUID id,
            UUID tenantId,
            UUID actorUserId,
            String action,
            String resourceType,
            UUID resourceId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues,
            Instant createdAt,
            String resourceLabel) {
        static AuditLogResponse from(AuditLogEntity e, AuditLogQueryService query) {
            return new AuditLogResponse(
                    e.getId(),
                    e.getTenantId(),
                    e.getActorUserId(),
                    e.getAction(),
                    e.getResourceType(),
                    e.getResourceId(),
                    e.getOldValues(),
                    e.getNewValues(),
                    e.getCreatedAt(),
                    query.resourceLabel(e));
        }
    }

    public record PagedAuditLogsResponse(
            List<AuditLogResponse> content, int page, int size, long totalElements, int totalPages) {}

    public record AuditFilterOptionsResponse(List<String> actions, List<String> resourceTypes) {}
}
