package com.aquasense.billing.application;

import com.aquasense.billing.api.BillingReceivablesQueryApi;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentEntity;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentRepository;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.platform.api.TenantQueryApi;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BillingReceivablesQueryService implements BillingReceivablesQueryApi {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceAdjustmentRepository adjustmentRepository;
    private final TenantQueryApi tenantQueryApi;
    private final BillingReceivablesOrgScopeService billingReceivablesOrgScopeService;
    private final BillingReceivablesBreakdownService billingReceivablesBreakdownService;

    public BillingReceivablesQueryService(
            InvoiceRepository invoiceRepository,
            InvoiceAdjustmentRepository adjustmentRepository,
            TenantQueryApi tenantQueryApi,
            BillingReceivablesOrgScopeService billingReceivablesOrgScopeService,
            @Lazy BillingReceivablesBreakdownService billingReceivablesBreakdownService) {
        this.invoiceRepository = invoiceRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.tenantQueryApi = tenantQueryApi;
        this.billingReceivablesOrgScopeService = billingReceivablesOrgScopeService;
        this.billingReceivablesBreakdownService = billingReceivablesBreakdownService;
    }

    @Transactional(readOnly = true)
    @Override
    public ReceivablesAgingReport summarizeAging(
            UUID tenantId, UUID customerId, Set<UUID> serviceConnectionIds, LocalDate asOfDate) {
        LocalDate effectiveAsOf = asOfDate != null ? asOfDate : LocalDate.now(resolveZone(tenantId));
        if (serviceConnectionIds != null && serviceConnectionIds.isEmpty()) {
            return emptyReport(tenantId, effectiveAsOf);
        }
        List<InvoiceEntity> invoices;
        if (serviceConnectionIds != null) {
            invoices = invoiceRepository.findByTenantIdAndStatusAndServiceConnectionIdIn(
                    tenantId, BillingInvoiceIssueService.STATUS_ISSUED, serviceConnectionIds);
        } else if (customerId != null) {
            invoices = invoiceRepository.findByTenantIdAndCustomerIdAndStatus(
                    tenantId, customerId, BillingInvoiceIssueService.STATUS_ISSUED);
        } else {
            invoices = invoiceRepository.findByTenantIdAndStatus(tenantId, BillingInvoiceIssueService.STATUS_ISSUED);
        }
        if (customerId != null) {
            invoices = invoices.stream().filter(invoice -> customerId.equals(invoice.getCustomerId())).toList();
        }
        if (invoices.isEmpty()) {
            return emptyReport(tenantId, effectiveAsOf);
        }
        List<UUID> invoiceIds = invoices.stream().map(InvoiceEntity::getId).toList();
        Map<UUID, List<InvoiceAdjustmentEntity>> adjustmentsByInvoice = adjustmentRepository
                .findByTenantIdAndInvoiceIdIn(tenantId, invoiceIds)
                .stream()
                .collect(Collectors.groupingBy(InvoiceAdjustmentEntity::getInvoiceId));

        AgingAccumulator accumulator = new AgingAccumulator();
        String currencyCode = tenantQueryApi.getCurrencyCode(tenantId);
        for (InvoiceEntity invoice : invoices) {
            BigDecimal balanceDue = BillingInvoiceAdjustmentService.computeBalanceDue(
                    invoice, adjustmentsByInvoice.getOrDefault(invoice.getId(), List.of()));
            if (balanceDue.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            currencyCode = invoice.getCurrencyCode();
            accumulate(accumulator, balanceDue, effectiveAsOf, invoice.getDueDate());
        }

        return new ReceivablesAgingReport(
                effectiveAsOf,
                currencyCode,
                accumulator.openInvoiceCount,
                accumulator.totalOutstanding,
                new AgingBucketTotals(
                        accumulator.current,
                        accumulator.days1To30,
                        accumulator.days31To60,
                        accumulator.days61To90,
                        accumulator.daysOver90));
    }

    @Transactional(readOnly = true)
    @Override
    public ReceivablesAgingReport summarizeAgingForOrganizationUnit(
            UUID tenantId, UUID organizationUnitId, UUID customerId, LocalDate asOfDate) {
        BillingReceivablesOrgScopeService.OrgReceivablesScope scope =
                billingReceivablesOrgScopeService.resolveScope(organizationUnitId);
        return summarizeAgingForScope(tenantId, customerId, scope, asOfDate);
    }

    @Transactional(readOnly = true)
    @Override
    public OrganizationAgingBreakdown organizationAgingBreakdown(
            UUID tenantId, UUID parentOrganizationUnitId, UUID customerId, LocalDate asOfDate) {
        return billingReceivablesBreakdownService.breakdown(parentOrganizationUnitId, customerId, asOfDate);
    }

    @Transactional(readOnly = true)
    @Override
    public OrganizationReceivablesScope resolveOrganizationReceivablesScope(UUID organizationUnitId) {
        BillingReceivablesOrgScopeService.OrgReceivablesScope scope =
                billingReceivablesOrgScopeService.resolveScope(organizationUnitId);
        return new OrganizationReceivablesScope(
                scope.organizationUnitId(), scope.serviceConnectionIds(), scope.customerIds());
    }

    @Transactional(readOnly = true)
    public ReceivablesAgingReport summarizeAgingForScope(
            UUID tenantId,
            UUID customerId,
            BillingReceivablesOrgScopeService.OrgReceivablesScope scope,
            LocalDate asOfDate) {
        if (customerId != null
                && scope.customerIds() != null
                && !scope.customerIds().contains(customerId)) {
            return summarizeAging(tenantId, customerId, Set.of(), asOfDate);
        }
        return summarizeAging(
                tenantId,
                customerId,
                scope.isTenantWide() ? null : scope.serviceConnectionIds(),
                asOfDate);
    }

    private ReceivablesAgingReport emptyReport(UUID tenantId, LocalDate asOfDate) {
        return new ReceivablesAgingReport(
                asOfDate,
                tenantQueryApi.getCurrencyCode(tenantId),
                0,
                BigDecimal.ZERO,
                new AgingBucketTotals(
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO));
    }

    private ZoneId resolveZone(UUID tenantId) {
        try {
            return ZoneId.of(tenantQueryApi.getTimezone(tenantId));
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    static void accumulate(AgingAccumulator accumulator, BigDecimal balanceDue, LocalDate asOf, LocalDate dueDate) {
        accumulator.openInvoiceCount++;
        accumulator.totalOutstanding = accumulator.totalOutstanding.add(balanceDue);
        long daysPastDue = dueDate.until(asOf).getDays();
        if (daysPastDue <= 0) {
            accumulator.current = accumulator.current.add(balanceDue);
        } else if (daysPastDue <= 30) {
            accumulator.days1To30 = accumulator.days1To30.add(balanceDue);
        } else if (daysPastDue <= 60) {
            accumulator.days31To60 = accumulator.days31To60.add(balanceDue);
        } else if (daysPastDue <= 90) {
            accumulator.days61To90 = accumulator.days61To90.add(balanceDue);
        } else {
            accumulator.daysOver90 = accumulator.daysOver90.add(balanceDue);
        }
    }

    public static final class AgingAccumulator {
        int openInvoiceCount;
        BigDecimal totalOutstanding = BigDecimal.ZERO;
        BigDecimal current = BigDecimal.ZERO;
        BigDecimal days1To30 = BigDecimal.ZERO;
        BigDecimal days31To60 = BigDecimal.ZERO;
        BigDecimal days61To90 = BigDecimal.ZERO;
        BigDecimal daysOver90 = BigDecimal.ZERO;
    }
}