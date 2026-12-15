package com.aquasense.shared.security;

import java.util.UUID;

public final class Roles {

    public static final String PLATFORM_OPERATOR = "ROLE_PLATFORM_OPERATOR";

    private Roles() {
    }

    public static String tenantAuthority(UUID tenantId) {
        return "TENANT_" + tenantId;
    }
}