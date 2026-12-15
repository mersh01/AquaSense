package com.aquasense.shared.events;

import java.util.UUID;

public record TenantMembershipGrantedEvent(UUID tenantId, UUID userId) {
}