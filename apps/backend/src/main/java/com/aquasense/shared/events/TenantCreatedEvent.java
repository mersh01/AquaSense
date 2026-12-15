package com.aquasense.shared.events;

import java.util.UUID;

public record TenantCreatedEvent(UUID tenantId) {
}