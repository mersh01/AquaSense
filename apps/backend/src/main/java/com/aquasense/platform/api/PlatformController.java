package com.aquasense.platform.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
public class PlatformController {

    @Value("${aquasense.api.base-path:/api/v1}")
    private String apiBasePath;

    @GetMapping("/info")
    PlatformInfoResponse info() {
        return new PlatformInfoResponse("AquaSense", "0.1.0-SNAPSHOT", apiBasePath);
    }
}