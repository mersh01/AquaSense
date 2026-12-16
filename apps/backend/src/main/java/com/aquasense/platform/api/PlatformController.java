package com.aquasense.platform.api;

import com.aquasense.platform.application.PlatformTenantLifecycleProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
public class PlatformController {

    private final String apiBasePath;
    private final PlatformTenantLifecycleProperties lifecycleProperties;

    public PlatformController(
            @Value("${aquasense.api.base-path:/api/v1}") String apiBasePath,
            PlatformTenantLifecycleProperties lifecycleProperties) {
        this.apiBasePath = apiBasePath;
        this.lifecycleProperties = lifecycleProperties;
    }

    @GetMapping("/info")
    PlatformInfoResponse info() {
        return new PlatformInfoResponse(
                "AquaSense",
                "0.1.0-SNAPSHOT",
                apiBasePath,
                lifecycleProperties.isRequiresApproval());
    }
}