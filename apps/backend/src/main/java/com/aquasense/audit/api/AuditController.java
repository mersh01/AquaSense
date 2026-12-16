package com.aquasense.audit.api;

import com.aquasense.audit.application.AuditRecordingService;
import com.aquasense.audit.infrastructure.AuditLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {

    private static final int MAX_PAGE_SIZE = 50;

    private final AuditRecordingService auditRecordingService;

    public AuditController(AuditRecordingService auditRecordingService) {
        this.auditRecordingService = auditRecordingService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"audit.log.read\")")
    PagedAuditLogsResponse list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<AuditLogEntity> result = auditRecordingService.listForCurrentTenant(
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return new PagedAuditLogsResponse(
                result.getContent().stream().map(AuditLogResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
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
            Instant createdAt) {
        static AuditLogResponse from(AuditLogEntity e) {
            return new AuditLogResponse(
                    e.getId(),
                    e.getTenantId(),
                    e.getActorUserId(),
                    e.getAction(),
                    e.getResourceType(),
                    e.getResourceId(),
                    e.getOldValues(),
                    e.getNewValues(),
                    e.getCreatedAt());
        }
    }

    public record PagedAuditLogsResponse(
            List<AuditLogResponse> content, int page, int size, long totalElements, int totalPages) {}
}
