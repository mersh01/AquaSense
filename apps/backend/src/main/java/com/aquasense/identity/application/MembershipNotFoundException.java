package com.aquasense.identity.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class MembershipNotFoundException extends RuntimeException {
    public MembershipNotFoundException(UUID tenantId, UUID userId) {
        super("Membership not found for tenant " + tenantId + " and user " + userId);
    }
}
