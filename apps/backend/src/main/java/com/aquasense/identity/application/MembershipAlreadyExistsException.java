package com.aquasense.identity.application;

import java.util.UUID;

public class MembershipAlreadyExistsException extends RuntimeException {

    public MembershipAlreadyExistsException(UUID tenantId, UUID userId) {
        super("Active membership already exists for user " + userId + " in tenant " + tenantId);
    }
}