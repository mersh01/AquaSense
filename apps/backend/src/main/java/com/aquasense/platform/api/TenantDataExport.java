package com.aquasense.platform.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Portable tenant data bundle for onboarding backup and offboarding preparation (FR-TEN-004 partial).
 * Deletion and legal retention enforcement remain out of scope until OQ-06 is resolved.
 */
public record TenantDataExport(
        int formatVersion,
        Instant exportedAt,
        TenantExportSection tenant,
        List<TenantSettingExport> settings,
        List<OrganizationLevelExport> organizationLevels,
        List<OrganizationUnitExport> organizationUnits,
        ExportCollection<OrganizationLevelRuleExport> organizationLevelRules,
        ExportCollection<CustomerExport> customers,
        ExportCollection<CustomerAccountExport> customerAccounts,
        ExportCollection<CustomerAccountOwnershipHistoryExport> customerAccountOwnershipHistory,
        ExportCollection<ServiceConnectionExport> serviceConnections,
        ExportCollection<ServiceConnectionOrganizationAssignmentHistoryExport>
                serviceConnectionOrganizationAssignmentHistory,
        ExportCollection<ServiceConnectionServiceAreaAssignmentHistoryExport>
                serviceConnectionServiceAreaAssignmentHistory,
        ExportCollection<DeviceExport> devices,
        ExportCollection<SupportTicketExport> supportTickets,
        ExportCollection<InvoiceExport> invoices,
        ExportCollection<WorkOrderExport> workOrders,
        ExportCollection<PaymentTransactionExport> paymentTransactions,
        ExportCollection<BillingPeriodExport> billingPeriods,
        ExportCollection<BillingBulkIssuanceJobExport> billingBulkIssuanceJobs,
        ExportCollection<BillingBulkIssuanceJobResultExport> billingBulkIssuanceJobResults,
        ExportCollection<MaintenanceRequestExport> maintenanceRequests,
        ExportCollection<TariffPlanExport> tariffPlans,
        ExportCollection<AlertExport> alerts,
        ExportCollection<InvoiceItemExport> invoiceItems,
        ExportCollection<MeterReadingExport> meterReadings,
        ExportCollection<TariffRuleExport> tariffRules,
        ExportCollection<DeviceInstallationExport> deviceInstallations,
        ExportCollection<DeviceCredentialExport> deviceCredentials,
        ExportCollection<PaymentAllocationExport> paymentAllocations,
        ExportCollection<FinancialLedgerEntryExport> financialLedgerEntries,
        ExportCollection<ServiceConnectionStatusHistoryExport> serviceConnectionStatusHistory,
        ExportCollection<ServiceConnectionStatusChangeRequestExport> serviceConnectionStatusChangeRequests,
        ExportCollection<InvoiceAdjustmentExport> invoiceAdjustments,
        ExportCollection<CustomerUserLinkExport> customerUserLinks,
        ExportCollection<PaymentRefundExport> paymentRefunds,
        ExportCollection<PaymentRefundAllocationExport> paymentRefundAllocations,
        ExportCollection<PaymentStatementBatchExport> paymentStatementBatches,
        ExportCollection<PaymentStatementLineExport> paymentStatementLines,
        ExportCollection<PaymentReconciliationExport> paymentReconciliations,
        ExportCollection<SupportTicketLinkExport> supportTicketLinks,
        ExportCollection<WorkOrderStatusHistoryExport> workOrderStatusHistory,
        ExportCollection<WorkOrderFieldEvidenceExport> workOrderFieldEvidence,
        ExportCollection<WorkOrderEvidencePhotoExport> workOrderEvidencePhotos,
        ExportCollection<WorkOrderPartUsedExport> workOrderPartsUsed,
        ExportCollection<AlertHistoryExport> alertHistory,
        ExportCollection<PreventiveMaintenanceScheduleExport> preventiveMaintenanceSchedules,
        ExportCollection<MeterReadingCorrectionExport> meterReadingCorrections,
        ExportCollection<GeographicAssetLocationHistoryExport> geographicAssetLocationHistory,
        ExportCollection<StockCountSessionExport> stockCountSessions,
        ExportCollection<StockCountLineExport> stockCountLines,
        ExportCollection<SupportTicketStatusHistoryExport> supportTicketStatusHistory,
        ExportCollection<GeographicAssetExport> geographicAssets,
        ExportCollection<StockMovementExport> stockMovements,
        ExportCollection<InventoryItemExport> inventoryItems,
        ExportCollection<StockLocationExport> stockLocations,
        ExportCollection<StockBalanceExport> stockBalances,
        ExportCollection<InventorySerialUnitExport> inventorySerialUnits,
        ExportCollection<ServiceBoundaryExport> serviceBoundaries,
        ExportCollection<StoredFileExport> storedFiles,
        ExportCollection<TelemetryIngestionFailureExport> telemetryIngestionFailures,
        ExportCollection<ManualMeterReadingSubmissionExport> manualMeterReadingSubmissions,
        ExportCollection<PlatformTenantLifecycleRequestExport> platformTenantLifecycleRequests,
        ExportCollection<TenantAuditLogExport> tenantAuditLogs,
        Map<String, Long> recordCounts
) {
    public static final int CURRENT_FORMAT_VERSION = 47;

    public record TenantExportSection(
            UUID id,
            String name,
            String code,
            String status,
            String timezone,
            String currencyCode,
            String contactEmail,
            String contactPhone,
            boolean nationalReportingParticipant
    ) {}

    public record TenantSettingExport(String settingKey, Map<String, Object> settingValue) {}

    public record OrganizationLevelExport(UUID id, String name, String code, int depth) {}

    public record OrganizationUnitExport(
            UUID id,
            UUID levelId,
            UUID parentId,
            String name,
            String code,
            String status
    ) {}

    public record OrganizationLevelRuleExport(
            UUID id, UUID parentLevelId, UUID childLevelId, Instant createdAt) {}

    public record CustomerExport(
            UUID id,
            String customerNumber,
            String customerType,
            String fullName,
            String phone,
            String email,
            String status
    ) {}

    public record CustomerAccountExport(
            UUID id,
            UUID customerId,
            String accountNumber,
            String accountType,
            String status,
            String billingCustomerClass
    ) {}

    public record CustomerAccountOwnershipHistoryExport(
            UUID id,
            UUID accountId,
            UUID customerId,
            Instant effectiveFrom,
            Instant effectiveUntil,
            String transferReason) {}

    public record ServiceConnectionExport(
            UUID id,
            UUID customerId,
            UUID accountId,
            UUID organizationUnitId,
            UUID serviceBoundaryId,
            String connectionNumber,
            String serviceType,
            String status,
            String serviceAddress,
            BigDecimal serviceLatitude,
            BigDecimal serviceLongitude,
            String serviceLocationSource,
            BigDecimal serviceLocationAccuracyMeters) {}

    public record ServiceConnectionOrganizationAssignmentHistoryExport(
            UUID id,
            UUID connectionId,
            UUID organizationUnitId,
            Instant effectiveFrom,
            Instant effectiveUntil,
            String assignmentReason) {}

    public record ServiceConnectionServiceAreaAssignmentHistoryExport(
            UUID id,
            UUID connectionId,
            UUID serviceBoundaryId,
            Instant effectiveFrom,
            Instant effectiveUntil,
            String assignmentReason) {}

    public record DeviceExport(
            UUID id,
            UUID deviceModelId,
            String serialNumber,
            String externalDeviceId,
            String status,
            String firmwareVersion,
            Instant lastSeenAt,
            BigDecimal installLatitude,
            BigDecimal installLongitude,
            String installLocationSource,
            BigDecimal installLocationAccuracyMeters) {}

    public record SupportTicketExport(
            UUID id,
            String ticketNumber,
            UUID customerId,
            UUID serviceConnectionId,
            String category,
            String subject,
            String priority,
            String status,
            UUID assignedTo,
            Instant createdAt,
            Instant resolvedAt,
            Instant closedAt,
            Instant firstRespondedAt,
            Instant slaResponseDueAt,
            Instant slaResolutionDueAt) {}

    public record InvoiceExport(
            UUID id,
            String invoiceNumber,
            UUID customerId,
            UUID serviceConnectionId,
            UUID billingPeriodId,
            String status,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            String currencyCode
    ) {}

    public record WorkOrderExport(
            UUID id,
            String number,
            UUID maintenanceRequestId,
            UUID organizationUnitId,
            String status,
            Instant scheduledAt,
            BigDecimal siteLatitude,
            BigDecimal siteLongitude,
            String siteLocationSource,
            BigDecimal siteLocationAccuracyMeters) {}

    public record PaymentTransactionExport(
            UUID id,
            UUID customerId,
            String provider,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            String status,
            Instant receivedAt
    ) {}

    public record BillingPeriodExport(
            UUID id, String name, LocalDate startDate, LocalDate endDate, String status) {}

    public record BillingBulkIssuanceJobExport(
            UUID id,
            UUID billingPeriodId,
            UUID tariffPlanId,
            String status,
            int pageSize,
            int maxConnections,
            int connectionsProcessed,
            int issuedCount,
            int skippedCount,
            int failedCount,
            Integer totalConnectionPages,
            String lastError,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt) {}

    public record BillingBulkIssuanceJobResultExport(
            UUID id,
            UUID jobId,
            UUID serviceConnectionId,
            String resultStatus,
            String resultReason,
            UUID invoiceId,
            String invoiceNumber) {}

    public record MaintenanceRequestExport(
            UUID id,
            UUID serviceConnectionId,
            String issueType,
            String priority,
            String status) {}

    public record TariffPlanExport(
            UUID id, String code, String name, String status, Instant effectiveFrom, String customerClass) {}

    public record AlertExport(
            UUID id,
            String alertType,
            String severity,
            String status,
            String title,
            String dedupeKey) {}

    public record InvoiceItemExport(
            UUID id,
            UUID invoiceId,
            int lineNumber,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount,
            String itemType) {}

    public record MeterReadingExport(
            UUID id,
            UUID deviceId,
            String messageId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            String validationStatus) {}

    public record TariffRuleExport(
            UUID id,
            UUID tariffPlanId,
            BigDecimal minimumUsage,
            BigDecimal maximumUsage,
            BigDecimal unitPrice,
            BigDecimal fixedCharge,
            String calculationType) {}

    public record DeviceInstallationExport(
            UUID id,
            UUID deviceId,
            UUID serviceConnectionId,
            Instant installedAt,
            Instant removedAt,
            String installationStatus) {}

    /** Credential registry metadata only (no secret material or secret store references). */
    public record DeviceCredentialExport(
            UUID id,
            UUID deviceId,
            String credentialType,
            Instant createdAt,
            Instant revokedAt) {}

    public record PaymentAllocationExport(
            UUID id,
            UUID paymentTransactionId,
            UUID invoiceId,
            BigDecimal allocatedAmount) {}

    public record FinancialLedgerEntryExport(
            UUID id,
            UUID customerId,
            String entryType,
            BigDecimal signedAmount,
            String currencyCode,
            String sourceModule,
            UUID sourceEntityId,
            String referenceCode,
            Instant effectiveAt) {}

    public record ServiceConnectionStatusHistoryExport(
            UUID id,
            UUID connectionId,
            String fromStatus,
            String toStatus,
            Instant changedAt,
            String notes) {}

    public record ServiceConnectionStatusChangeRequestExport(
            UUID id,
            UUID connectionId,
            String fromStatus,
            String toStatus,
            String status,
            String notes,
            Instant requestedAt,
            Instant decidedAt,
            String decisionReason) {}

    public record InvoiceAdjustmentExport(
            UUID id,
            UUID invoiceId,
            String adjustmentType,
            BigDecimal amount,
            String reason,
            String status,
            Instant createdAt) {}

    public record CustomerUserLinkExport(
            UUID id, UUID customerId, UUID userId, String status, Instant createdAt) {}

    public record PaymentRefundExport(
            UUID id,
            UUID paymentTransactionId,
            BigDecimal amount,
            String reason,
            String status,
            Instant refundedAt) {}

    public record PaymentRefundAllocationExport(
            UUID id, UUID paymentRefundId, UUID invoiceId, BigDecimal reversedAmount) {}

    public record PaymentStatementBatchExport(
            UUID id,
            String provider,
            String statementReference,
            LocalDate periodFrom,
            LocalDate periodTo,
            String status,
            Instant importedAt,
            Instant matchedAt,
            Instant createdAt) {}

    public record PaymentStatementLineExport(
            UUID id,
            UUID batchId,
            int lineNumber,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            Instant transactionAt,
            String matchStatus,
            String discrepancyType,
            UUID matchedPaymentId,
            Instant createdAt) {}

    public record PaymentReconciliationExport(
            UUID id,
            UUID paymentTransactionId,
            String reconciliationReference,
            String status,
            String notes,
            Instant reconciledAt,
            Instant createdAt) {}

    public record SupportTicketLinkExport(
            UUID id, UUID ticketId, String linkType, UUID linkedEntityId) {}

    public record WorkOrderStatusHistoryExport(
            UUID id,
            UUID workOrderId,
            String fromStatus,
            String toStatus,
            Instant changedAt,
            String notes) {}

    public record WorkOrderFieldEvidenceExport(
            UUID id,
            UUID workOrderId,
            String inspectionNotes,
            String installationDetails,
            Instant recordedAt) {}

    public record WorkOrderEvidencePhotoExport(
            UUID id, UUID evidenceId, String storageUri, String caption) {}

    public record WorkOrderPartUsedExport(
            UUID id,
            UUID workOrderId,
            UUID evidenceId,
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            UUID stockMovementId,
            String notes) {}

    public record AlertHistoryExport(
            UUID id,
            UUID alertId,
            String action,
            String fromStatus,
            String toStatus,
            Instant createdAt,
            String notes) {}

    public record PreventiveMaintenanceScheduleExport(
            UUID id,
            UUID organizationUnitId,
            UUID deviceId,
            UUID serviceConnectionId,
            String title,
            String description,
            int intervalDays,
            Instant nextDueAt,
            Instant lastCompletedAt,
            UUID openWorkOrderId,
            String status) {}

    public record MeterReadingCorrectionExport(
            UUID id,
            UUID meterReadingId,
            BigDecimal originalValue,
            BigDecimal correctedValue,
            String originalUnit,
            String correctedUnit,
            String reason,
            String calculationVersion,
            Instant createdAt) {}

    public record GeographicAssetLocationHistoryExport(
            UUID id,
            UUID geographicAssetId,
            Instant changedAt,
            String changeKind,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters,
            String notes) {}

    public record StockCountSessionExport(
            UUID id, UUID stockLocationId, String status, Instant submittedAt, Instant createdAt) {}

    public record StockCountLineExport(
            UUID id,
            UUID sessionId,
            UUID inventoryItemId,
            BigDecimal systemQuantityOnHand,
            BigDecimal countedQuantity,
            BigDecimal varianceQuantity,
            String lineStatus,
            UUID adjustmentMovementId,
            Instant approvedAt,
            String rejectionReason) {}

    public record SupportTicketStatusHistoryExport(
            UUID id,
            UUID ticketId,
            String fromStatus,
            String toStatus,
            Instant changedAt,
            String notes) {}

    public record GeographicAssetExport(
            UUID id,
            UUID organizationUnitId,
            String assetType,
            String name,
            String geometryType,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters,
            UUID linkedDeviceId,
            UUID linkedWorkOrderId,
            UUID linkedServiceConnectionId,
            Instant createdAt,
            Instant updatedAt) {}

    public record StockMovementExport(
            UUID id,
            UUID inventoryItemId,
            UUID stockLocationId,
            String movementType,
            BigDecimal quantity,
            String referenceNumber,
            UUID relatedMovementId,
            String notes,
            Instant createdAt) {}

    public record InventoryItemExport(
            UUID id,
            String itemCode,
            String name,
            String category,
            String unitOfMeasure,
            boolean tracksSerial,
            BigDecimal minimumStock,
            String status,
            Instant createdAt,
            Instant updatedAt) {}

    public record StockLocationExport(
            UUID id,
            UUID organizationUnitId,
            String name,
            String code,
            String status,
            Instant createdAt,
            Instant updatedAt) {}

    public record StockBalanceExport(
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantityOnHand,
            Instant updatedAt) {}

    public record InventorySerialUnitExport(
            UUID id,
            UUID inventoryItemId,
            String serialNumber,
            UUID stockLocationId,
            String status,
            UUID deviceId,
            Instant linkedAt,
            Instant createdAt,
            Instant updatedAt) {}

    public record ServiceBoundaryExport(
            UUID id,
            UUID organizationUnitId,
            String name,
            Map<String, Object> boundaryGeojson,
            Instant createdAt,
            Instant updatedAt) {}

    public record StoredFileExport(
            UUID id,
            String originalFilename,
            String contentType,
            long sizeBytes,
            String contentSha256,
            String storageBackend,
            String storageKey,
            Instant createdAt) {}

    public record TelemetryIngestionFailureExport(
            UUID id,
            UUID deviceId,
            String externalDeviceId,
            String messageId,
            String failureCode,
            String failureDetail,
            Instant receivedAt,
            String replayStatus,
            Instant replayedAt,
            UUID replayReadingId,
            Instant discardedAt) {}

    public record ManualMeterReadingSubmissionExport(
            UUID id,
            UUID deviceId,
            UUID meterReadingId,
            String evidenceStorageUri,
            String evidenceNotes,
            String approvalStatus,
            Instant submittedAt,
            Instant reviewedAt,
            String reviewNotes) {}

    public record PlatformTenantLifecycleRequestExport(
            UUID id,
            String action,
            String status,
            Instant createdAt,
            Instant decidedAt) {}

    public record TenantAuditLogExport(
            UUID id,
            String action,
            String resourceType,
            UUID resourceId,
            UUID organizationUnitId,
            Map<String, Object> oldValues,
            Map<String, Object> newValues,
            Instant createdAt) {}

    public record ExportCollection<T>(int totalCount, int exportedCount, boolean truncated, List<T> items) {}
}