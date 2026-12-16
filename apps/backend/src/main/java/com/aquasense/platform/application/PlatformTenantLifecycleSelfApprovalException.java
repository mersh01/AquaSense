package com.aquasense.platform.application;

public class PlatformTenantLifecycleSelfApprovalException extends RuntimeException {

    public PlatformTenantLifecycleSelfApprovalException() {
        super("A different platform operator must approve the lifecycle request");
    }
}