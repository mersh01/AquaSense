package com.aquasense.platform.application;

public class DuplicateTenantCodeException extends RuntimeException {

    public DuplicateTenantCodeException(String code) {
        super("Tenant code already exists: " + code);
    }
}