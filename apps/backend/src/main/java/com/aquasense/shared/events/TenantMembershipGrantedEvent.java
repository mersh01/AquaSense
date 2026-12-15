package com.aquasense.shared.events;

import java.util.UUID;

public record TenantMembershipGrantedEvent(UUID tenantId, UUID userId, String initialRoleCode) {

    public TenantMembershipGrantedEvent(UUID tenantId, UUID userId) {
        this(tenantId, userId, null);
    }
}