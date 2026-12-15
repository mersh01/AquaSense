package com.aquasense.audit.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.audit.infrastructure.AuditLogEntity;
import com.aquasense.audit.infrastructure.AuditLogRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditRecordingService implements AuditRecordingApi {

    private final AuditLogRepository auditLogRepository;

    public AuditRecordingService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    @Transactional
    public void recordPlatformAction(
            String action,
            String resourceType,
            UUID resourceId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues) {
        AuditLogEntity entity = new AuditLogEntity();
        entity.setTenantId(resourceType.equals("TENANT") ? resourceId : null);
        entity.setAction(action);
        entity.setResourceType(resourceType);
        entity.setResourceId(resourceId);
        entity.setOldValues(oldValues != null ? oldValues : Map.of());
        Map<String, Object> enrichedNew = new HashMap<>(newValues != null ? newValues : Map.of());
        resolveActorPrincipal().ifPresent(actor -> enrichedNew.put("actorPrincipal", actor));
        entity.setNewValues(enrichedNew);
        auditLogRepository.save(entity);
    }

    private static java.util.Optional<String> resolveActorPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(authentication.getName());
    }
}