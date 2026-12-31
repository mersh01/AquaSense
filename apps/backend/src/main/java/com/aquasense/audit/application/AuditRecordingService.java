package com.aquasense.audit.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.audit.infrastructure.AuditLogEntity;
import com.aquasense.audit.infrastructure.AuditLogRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditRecordingService implements AuditRecordingApi {

    private final AuditLogRepository auditLogRepository;

    public AuditRecordingService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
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
        entity.setOldValues(AuditSecretRedactor.redact(oldValues));
        Map<String, Object> enrichedNew = new HashMap<>(AuditSecretRedactor.redact(newValues));
        resolveActorPrincipal().ifPresent(actor -> enrichedNew.put("actorPrincipal", actor));
        entity.setNewValues(enrichedNew);
        auditLogRepository.save(entity);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordTenantAction(
            UUID tenantId,
            UUID actorUserId,
            String action,
            String resourceType,
            UUID resourceId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues) {
        AuditLogEntity entity = new AuditLogEntity();
        entity.setTenantId(tenantId);
        entity.setActorUserId(actorUserId);
        entity.setAction(action);
        entity.setResourceType(resourceType);
        entity.setResourceId(resourceId);
        entity.setOldValues(AuditSecretRedactor.redact(oldValues));
        Map<String, Object> enrichedNew = new HashMap<>(AuditSecretRedactor.redact(newValues));
        resolveActorPrincipal().ifPresent(actor -> enrichedNew.put("actorPrincipal", actor));
        entity.setNewValues(enrichedNew);
        auditLogRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntity> listForCurrentTenant(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return auditLogRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
    }

    @Transactional(readOnly = true)
    public List<String> distinctActionsForCurrentTenant() {
        return auditLogRepository.distinctActions(TenantContext.requireTenantId());
    }

    @Transactional(readOnly = true)
    public List<String> distinctResourceTypesForCurrentTenant() {
        return auditLogRepository.distinctResourceTypes(TenantContext.requireTenantId());
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntity> searchForCurrentTenant(
            String action, String resourceType, Instant from, Instant to, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return auditLogRepository.search(tenantId, action, resourceType, from, to, pageable);
    }

    @Transactional(readOnly = true)
    public List<AuditLogEntity> exportForCurrentTenant(
            String action, String resourceType, Instant from, Instant to) {
        UUID tenantId = TenantContext.requireTenantId();
        return auditLogRepository
                .search(tenantId, action, resourceType, from, to, PageRequest.of(0, 5000))
                .getContent();
    }

    private static java.util.Optional<String> resolveActorPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(authentication.getName());
    }
}