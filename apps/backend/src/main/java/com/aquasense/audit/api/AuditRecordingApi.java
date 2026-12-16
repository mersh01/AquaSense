package com.aquasense.audit.api;

import java.util.Map;
import java.util.UUID;

public interface AuditRecordingApi {

    void recordPlatformAction(
            String action,
            String resourceType,
            UUID resourceId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues);

    void recordTenantAction(
            UUID tenantId,
            UUID actorUserId,
            String action,
            String resourceType,
            UUID resourceId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues);
}