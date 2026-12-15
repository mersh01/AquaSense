package com.aquasense.platform.api;

import java.util.UUID;

public record TenantSummary(UUID id, String name, String code, TenantStatus status) {
}