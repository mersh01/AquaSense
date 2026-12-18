package com.aquasense.platform.api;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.platform.application.TenantDataExportService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.platform.api.TenantWorkloadLimits;
import com.aquasense.platform.api.TenantWorkloadQuotaApi;
import com.aquasense.platform.api.TenantWorkloadSnapshot;
import com.aquasense.platform.infrastructure.TenantEntity;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/platform/tenants")
@PreAuthorize("hasRole('PLATFORM_OPERATOR')")
public class PlatformTenantController {

    private final TenantManagementService tenantManagementService;
    private final TenantDataExportService tenantDataExportService;
    private final TenantWorkloadQuotaApi workloadQuotaApi;
    private final AuditRecordingApi auditRecordingApi;
    private final ObjectMapper objectMapper;

    public PlatformTenantController(
            TenantManagementService tenantManagementService,
            TenantDataExportService tenantDataExportService,
            TenantWorkloadQuotaApi workloadQuotaApi,
            AuditRecordingApi auditRecordingApi,
            ObjectMapper objectMapper) {
        this.tenantManagementService = tenantManagementService;
        this.tenantDataExportService = tenantDataExportService;
        this.workloadQuotaApi = workloadQuotaApi;
        this.auditRecordingApi = auditRecordingApi;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    List<TenantResponse> list() {
        return tenantManagementService.list().stream().map(TenantResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TenantResponse create(@Valid @RequestBody CreateTenantRequest request) {
        TenantEntity entity = tenantManagementService.create(
                request.name(),
                request.code(),
                request.timezone(),
                request.currencyCode());
        return TenantResponse.from(entity);
    }

    @GetMapping("/{id}")
    TenantResponse get(@PathVariable UUID id) {
        return TenantResponse.from(tenantManagementService.get(id));
    }

    @GetMapping("/{id}/workload")
    TenantWorkloadSnapshot workload(@PathVariable UUID id) {
        tenantManagementService.get(id);
        return workloadQuotaApi.getSnapshot(id);
    }

    @PatchMapping("/{id}/quotas")
    TenantWorkloadLimits updateQuotas(@PathVariable UUID id, @Valid @RequestBody TenantWorkloadLimits limits) {
        tenantManagementService.get(id);
        TenantWorkloadLimits previous = workloadQuotaApi.getSnapshot(id).limits();
        TenantWorkloadLimits updated = workloadQuotaApi.updateLimitsForTenant(id, limits);
        Map<String, Object> before = quotaAuditMap(previous);
        Map<String, Object> after = quotaAuditMap(updated);
        auditRecordingApi.recordPlatformAction(
                "TENANT_QUOTAS_UPDATED", "TENANT", id, before, after);
        return updated;
    }

    @GetMapping(value = "/{id}/export", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<byte[]> export(@PathVariable UUID id) throws Exception {
        TenantEntity tenant = tenantManagementService.get(id);
        TenantDataExport payload = tenantDataExportService.export(id);
        Map<String, Object> exportAudit = new LinkedHashMap<>();
        exportAudit.put("formatVersion", payload.formatVersion());
        exportAudit.put("customerCount", payload.customers().totalCount());
        exportAudit.put("serviceConnectionCount", payload.serviceConnections().totalCount());
        exportAudit.put("deviceCount", payload.devices().totalCount());
        exportAudit.put("supportTicketCount", payload.supportTickets().totalCount());
        exportAudit.put("invoiceCount", payload.invoices().totalCount());
        exportAudit.put("workOrderCount", payload.workOrders().totalCount());
        exportAudit.put("paymentTransactionCount", payload.paymentTransactions().totalCount());
        exportAudit.put("billingPeriodCount", payload.billingPeriods().totalCount());
        exportAudit.put("billingBulkIssuanceJobCount", payload.billingBulkIssuanceJobs().totalCount());
        exportAudit.put(
                "billingBulkIssuanceJobResultCount", payload.billingBulkIssuanceJobResults().totalCount());
        exportAudit.put("maintenanceRequestCount", payload.maintenanceRequests().totalCount());
        exportAudit.put("tariffPlanCount", payload.tariffPlans().totalCount());
        exportAudit.put("alertCount", payload.alerts().totalCount());
        exportAudit.put("invoiceItemCount", payload.invoiceItems().totalCount());
        exportAudit.put("meterReadingCount", payload.meterReadings().totalCount());
        exportAudit.put("tariffRuleCount", payload.tariffRules().totalCount());
        exportAudit.put("deviceInstallationCount", payload.deviceInstallations().totalCount());
        exportAudit.put("deviceCredentialCount", payload.deviceCredentials().totalCount());
        exportAudit.put("paymentAllocationCount", payload.paymentAllocations().totalCount());
        exportAudit.put("financialLedgerEntryCount", payload.financialLedgerEntries().totalCount());
        exportAudit.put(
                "serviceConnectionStatusHistoryCount", payload.serviceConnectionStatusHistory().totalCount());
        exportAudit.put("invoiceAdjustmentCount", payload.invoiceAdjustments().totalCount());
        exportAudit.put("customerUserLinkCount", payload.customerUserLinks().totalCount());
        exportAudit.put("paymentRefundCount", payload.paymentRefunds().totalCount());
        exportAudit.put("paymentRefundAllocationCount", payload.paymentRefundAllocations().totalCount());
        exportAudit.put("paymentStatementBatchCount", payload.paymentStatementBatches().totalCount());
        exportAudit.put("paymentStatementLineCount", payload.paymentStatementLines().totalCount());
        exportAudit.put("paymentReconciliationCount", payload.paymentReconciliations().totalCount());
        exportAudit.put("organizationLevelRuleCount", payload.organizationLevelRules().totalCount());
        exportAudit.put("supportTicketLinkCount", payload.supportTicketLinks().totalCount());
        exportAudit.put("workOrderStatusHistoryCount", payload.workOrderStatusHistory().totalCount());
        exportAudit.put("workOrderFieldEvidenceCount", payload.workOrderFieldEvidence().totalCount());
        exportAudit.put("workOrderEvidencePhotoCount", payload.workOrderEvidencePhotos().totalCount());
        exportAudit.put("workOrderPartUsedCount", payload.workOrderPartsUsed().totalCount());
        exportAudit.put("alertHistoryCount", payload.alertHistory().totalCount());
        exportAudit.put(
                "preventiveMaintenanceScheduleCount", payload.preventiveMaintenanceSchedules().totalCount());
        exportAudit.put("meterReadingCorrectionCount", payload.meterReadingCorrections().totalCount());
        exportAudit.put(
                "geographicAssetLocationHistoryCount", payload.geographicAssetLocationHistory().totalCount());
        exportAudit.put("stockCountSessionCount", payload.stockCountSessions().totalCount());
        exportAudit.put("stockCountLineCount", payload.stockCountLines().totalCount());
        exportAudit.put(
                "supportTicketStatusHistoryCount", payload.supportTicketStatusHistory().totalCount());
        exportAudit.put("geographicAssetCount", payload.geographicAssets().totalCount());
        exportAudit.put("stockMovementCount", payload.stockMovements().totalCount());
        exportAudit.put("inventoryItemCount", payload.inventoryItems().totalCount());
        exportAudit.put("stockLocationCount", payload.stockLocations().totalCount());
        exportAudit.put("stockBalanceCount", payload.stockBalances().totalCount());
        exportAudit.put("inventorySerialUnitCount", payload.inventorySerialUnits().totalCount());
        exportAudit.put("serviceBoundaryCount", payload.serviceBoundaries().totalCount());
        exportAudit.put("storedFileCount", payload.storedFiles().totalCount());
        exportAudit.put(
                "telemetryIngestionFailureCount", payload.telemetryIngestionFailures().totalCount());
        exportAudit.put(
                "manualMeterReadingSubmissionCount", payload.manualMeterReadingSubmissions().totalCount());
        exportAudit.put(
                "platformTenantLifecycleRequestCount", payload.platformTenantLifecycleRequests().totalCount());
        exportAudit.put("tenantAuditLogCount", payload.tenantAuditLogs().totalCount());
        auditRecordingApi.recordPlatformAction(
                "TENANT_DATA_EXPORTED", "TENANT", id, Map.of(), exportAudit);
        byte[] body = objectMapper.writeValueAsBytes(payload);
        String filename = "aquasense-tenant-" + tenant.getCode() + "-export.json";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }

    @PatchMapping("/{id}")
    TenantResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateTenantRequest request) {
        TenantEntity entity = tenantManagementService.update(
                id, request.name(), request.contactEmail(), request.contactPhone());
        return TenantResponse.from(entity);
    }

    @PostMapping("/{id}/suspend")
    TenantResponse suspend(@PathVariable UUID id, Authentication authentication) {
        String principal = authentication != null ? authentication.getName() : "unknown";
        return TenantResponse.from(tenantManagementService.suspend(id, principal));
    }

    @PostMapping("/{id}/activate")
    TenantResponse activate(@PathVariable UUID id, Authentication authentication) {
        String principal = authentication != null ? authentication.getName() : "unknown";
        return TenantResponse.from(tenantManagementService.activate(id, principal));
    }

    @PatchMapping("/{id}/national-reporting")
    TenantResponse updateNationalReporting(
            @PathVariable UUID id, @Valid @RequestBody UpdateNationalReportingRequest request) {
        return TenantResponse.from(tenantManagementService.setNationalReportingParticipant(
                id, request.participant()));
    }

    public record UpdateNationalReportingRequest(boolean participant) {}

    public record CreateTenantRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String timezone,
            @NotBlank @Size(min = 3, max = 3) String currencyCode
    ) {
    }

    public record UpdateTenantRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 255) String contactEmail,
            @Size(max = 30) String contactPhone
    ) {
    }

    private static Map<String, Object> quotaAuditMap(TenantWorkloadLimits limits) {
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("maxCustomers", limits.maxCustomers());
        map.put("maxServiceConnections", limits.maxServiceConnections());
        map.put("maxDevices", limits.maxDevices());
        map.put("maxTenantMemberships", limits.maxTenantMemberships());
        return map;
    }

    public record TenantResponse(
            UUID id,
            String name,
            String code,
            String status,
            String timezone,
            String currencyCode,
            String contactEmail,
            String contactPhone,
            boolean nationalReportingParticipant
    ) {
        static TenantResponse from(TenantEntity entity) {
            return new TenantResponse(
                    entity.getId(),
                    entity.getName(),
                    entity.getCode(),
                    entity.getStatus().name(),
                    entity.getTimezone(),
                    entity.getCurrencyCode(),
                    entity.getContactEmail(),
                    entity.getContactPhone(),
                    entity.isNationalReportingParticipant());
        }
    }
}