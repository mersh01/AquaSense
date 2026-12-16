package com.aquasense.reporting.api;

import com.aquasense.reporting.application.NationalReportingService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/reports")
@PreAuthorize("hasRole('PLATFORM_OPERATOR')")
public class PlatformNationalReportingController {

    private final NationalReportingService nationalReportingService;

    public PlatformNationalReportingController(NationalReportingService nationalReportingService) {
        this.nationalReportingService = nationalReportingService;
    }

    @GetMapping("/national-indicators")
    NationalReportingService.NationalIndicatorsReport nationalIndicators() {
        return nationalReportingService.getNationalIndicators();
    }
}