package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingIssuanceExceptionReportService;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing")
public class BillingIssuanceExceptionController {

    private static final int MAX_PAGE_SIZE = 100;

    private final BillingIssuanceExceptionReportService reportService;

    public BillingIssuanceExceptionController(BillingIssuanceExceptionReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/issuance-exceptions")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.preview.read')")
    IssuanceExceptionReportResponse report(
            @RequestParam UUID billingPeriodId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        var report = reportService.report(billingPeriodId, PageRequest.of(page, safeSize));
        return IssuanceExceptionReportResponse.from(report);
    }

    public record IssuanceExceptionReportResponse(
            UUID billingPeriodId,
            String billingPeriodName,
            int page,
            int size,
            long scannedConnections,
            int totalPages,
            List<IssuanceExceptionResponse> exceptions) {

        static IssuanceExceptionReportResponse from(BillingIssuanceExceptionReportService.IssuanceExceptionReport report) {
            return new IssuanceExceptionReportResponse(
                    report.billingPeriodId(),
                    report.billingPeriodName(),
                    report.page(),
                    report.size(),
                    report.scannedConnections(),
                    report.totalPages(),
                    report.exceptions().stream().map(IssuanceExceptionResponse::from).toList());
        }
    }

    public record IssuanceExceptionResponse(
            UUID serviceConnectionId,
            UUID customerId,
            UUID customerAccountId,
            UUID organizationUnitId,
            String connectionStatus,
            List<String> exceptionCodes,
            String connectionNumber) {

        static IssuanceExceptionResponse from(BillingIssuanceExceptionReportService.IssuanceException row) {
            return new IssuanceExceptionResponse(
                    row.serviceConnectionId(),
                    row.customerId(),
                    row.customerAccountId(),
                    row.organizationUnitId(),
                    row.connectionStatus(),
                    row.exceptionCodes(),
                    row.connectionNumber());
        }
    }
}