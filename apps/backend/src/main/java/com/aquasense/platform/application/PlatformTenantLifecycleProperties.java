package com.aquasense.platform.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aquasense.platform.tenant-lifecycle")
public class PlatformTenantLifecycleProperties {

    /**
     * When true, suspend/activate require a second platform operator approval (FR-TEN-002 / FR-IAM-009).
     */
    private boolean requiresApproval;

    public boolean isRequiresApproval() {
        return requiresApproval;
    }

    public void setRequiresApproval(boolean requiresApproval) {
        this.requiresApproval = requiresApproval;
    }
}