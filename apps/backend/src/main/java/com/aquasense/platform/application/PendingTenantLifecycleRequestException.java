package com.aquasense.platform.application;

public class PendingTenantLifecycleRequestException extends RuntimeException {

    public PendingTenantLifecycleRequestException(String action) {
        super("A pending " + action + " request already exists for this tenant");
    }
}