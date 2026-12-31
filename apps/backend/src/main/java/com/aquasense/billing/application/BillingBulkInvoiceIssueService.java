package com.aquasense.billing.application;

import com.aquasense.billing.infrastructure.BillingPeriodEntity;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class BillingBulkInvoiceIssueService {

    public static final String RESULT_ISSUED = "ISSUED";
    public static final String RESULT_SKIPPED = "SKIPPED";
    public static final String RESULT_FAILED = "FAILED";

    public static final String REASON_ALREADY_INVOICED = "ALREADY_INVOICED";
    public static final String REASON_NO_ACTIVE_METER = "NO_ACTIVE_METER";

    private final BillingPeriodManagementService billingPeriodManagementService;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final DeviceQueryApi deviceQueryApi;
    private final InvoiceRepository invoiceRepository;
    private final BillingInvoiceIssueService invoiceIssueService;
    private final BulkBillingTransaction transactions;

    public BillingBulkInvoiceIssueService(
            BillingPeriodManagementService billingPeriodManagementService,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            DeviceQueryApi deviceQueryApi,
            InvoiceRepository invoiceRepository,
            BillingInvoiceIssueService invoiceIssueService,
            BulkBillingTransaction transactions) {
        this.billingPeriodManagementService = billingPeriodManagementService;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.deviceQueryApi = deviceQueryApi;
        this.invoiceRepository = invoiceRepository;
        this.invoiceIssueService = invoiceIssueService;
        this.transactions = transactions;
    }

    public BulkIssueReport bulkIssue(
            UUID tariffPlanId,
            UUID billingPeriodId,
            LocalDate issueDate,
            LocalDate dueDate,
            Pageable pageable) {
        return bulkIssue(tariffPlanId, billingPeriodId, issueDate, dueDate, pageable, Integer.MAX_VALUE);
    }

    BulkIssueReport bulkIssue(
            UUID tariffPlanId,
            UUID billingPeriodId,
            LocalDate issueDate,
            LocalDate dueDate,
            Pageable pageable,
            int remaining) {
        UUID tenantId = TenantContext.requireTenantId();
        BillingPeriodEntity period = billingPeriodManagementService.get(billingPeriodId);
        if (!BillingPeriodManagementService.STATUS_OPEN.equals(period.getStatus())) {
            throw new BillingPeriodNotOpenForInvoiceException(billingPeriodId);
        }

        Set<UUID> invoicedConnections = transactions.execute(() ->
                invoiceRepository.findServiceConnectionIdsByTenantIdAndBillingPeriodId(tenantId, billingPeriodId));
        Page<ServiceConnectionQueryApi.ServiceConnectionRef> connections = serviceConnectionQueryApi.listConnections(
                tenantId, pageable, ServiceConnectionQueryApi.STATUS_ACTIVE);

        int issuedCount = 0;
        int skippedCount = 0;
        int failedCount = 0;
        List<BulkIssueConnectionResult> results = new ArrayList<>();

        for (ServiceConnectionQueryApi.ServiceConnectionRef connection : connections.getContent()) {
            // Keep page offsets stable, but never issue past the job's final partial page.
            if (results.size() >= remaining) {
                break;
            }
            UUID connectionId = connection.id();
            if (invoicedConnections.contains(connectionId)) {
                skippedCount++;
                results.add(new BulkIssueConnectionResult(
                        connectionId, RESULT_SKIPPED, REASON_ALREADY_INVOICED, null, null, null));
                continue;
            }
            if (deviceQueryApi.findActiveDeviceForServiceConnection(tenantId, connectionId).isEmpty()) {
                skippedCount++;
                results.add(new BulkIssueConnectionResult(
                        connectionId, RESULT_SKIPPED, REASON_NO_ACTIVE_METER, null, null, null));
                continue;
            }
            try {
                BillingInvoiceIssueService.IssuedInvoice issued = transactions.execute(
                        () -> invoiceIssueService.issue(
                                tariffPlanId, billingPeriodId, connectionId, issueDate, dueDate, null));
                if (issued == null) {
                    failedCount++;
                    results.add(new BulkIssueConnectionResult(
                            connectionId, RESULT_FAILED, "TRANSACTION_ABORTED", null, null, null));
                    continue;
                }
                issuedCount++;
                invoicedConnections.add(connectionId);
                results.add(new BulkIssueConnectionResult(
                        connectionId,
                        RESULT_ISSUED,
                        null,
                        issued.invoice().getId(),
                        issued.invoice().getInvoiceNumber(),
                        null));
            } catch (DuplicateInvoiceForPeriodException ex) {
                skippedCount++;
                invoicedConnections.add(connectionId);
                results.add(new BulkIssueConnectionResult(
                        connectionId, RESULT_SKIPPED, REASON_ALREADY_INVOICED, null, null, null));
            } catch (RuntimeException ex) {
                failedCount++;
                results.add(new BulkIssueConnectionResult(
                        connectionId, RESULT_FAILED, ex.getClass().getSimpleName(), null, null, null));
            }
        }

        var numbers = serviceConnectionQueryApi.connectionNumbers(
                tenantId, results.stream().map(BulkIssueConnectionResult::serviceConnectionId).toList());
        results.replaceAll(row -> new BulkIssueConnectionResult(
                row.serviceConnectionId(),
                row.status(),
                row.reason(),
                row.invoiceId(),
                row.invoiceNumber(),
                numbers.get(row.serviceConnectionId())));

        return new BulkIssueReport(
                billingPeriodId,
                period.getName(),
                tariffPlanId,
                connections.getNumber(),
                connections.getSize(),
                connections.getTotalElements(),
                connections.getTotalPages(),
                issuedCount,
                skippedCount,
                failedCount,
                results);
    }

    public record BulkIssueConnectionResult(
            UUID serviceConnectionId,
            String status,
            String reason,
            UUID invoiceId,
            String invoiceNumber,
            String connectionNumber) {}

    public record BulkIssueReport(
            UUID billingPeriodId,
            String billingPeriodName,
            UUID tariffPlanId,
            int page,
            int size,
            long totalConnections,
            int totalPages,
            int issuedCount,
            int skippedCount,
            int failedCount,
            List<BulkIssueConnectionResult> results) {}
}