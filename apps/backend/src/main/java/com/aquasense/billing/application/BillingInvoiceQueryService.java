package com.aquasense.billing.application;

import com.aquasense.billing.api.UnknownInvoiceException;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentEntity;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentRepository;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceItemEntity;
import com.aquasense.billing.infrastructure.InvoiceItemRepository;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BillingInvoiceQueryService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final InvoiceAdjustmentRepository adjustmentRepository;
    private final BillingPeriodManagementService billingPeriodManagementService;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;

    public BillingInvoiceQueryService(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            InvoiceAdjustmentRepository adjustmentRepository,
            BillingPeriodManagementService billingPeriodManagementService,
            ServiceConnectionQueryApi serviceConnectionQueryApi) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.billingPeriodManagementService = billingPeriodManagementService;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
    }

    @Transactional(readOnly = true)
    public Page<InvoiceListSummary> list(UUID billingPeriodId, UUID customerId, Pageable pageable) {
        return list(billingPeriodId, customerId, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<InvoiceListSummary> list(UUID billingPeriodId, UUID customerId, String q, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (billingPeriodId != null && customerId != null) {
            throw new IllegalArgumentException("Specify billingPeriodId or customerId, not both");
        }
        if (billingPeriodId != null) {
            billingPeriodManagementService.get(billingPeriodId);
        }
        Page<InvoiceEntity> page = invoiceRepository.search(tenantId, billingPeriodId, customerId, q, pageable);
        if (page.isEmpty()) {
            return page.map(invoice -> new InvoiceListSummary(invoice, BigDecimal.ZERO));
        }
        List<UUID> invoiceIds =
                page.getContent().stream().map(InvoiceEntity::getId).toList();
        Map<UUID, List<InvoiceAdjustmentEntity>> adjustmentsByInvoice = adjustmentRepository
                .findByTenantIdAndInvoiceIdIn(tenantId, invoiceIds)
                .stream()
                .collect(Collectors.groupingBy(InvoiceAdjustmentEntity::getInvoiceId));
        return page.map(invoice -> new InvoiceListSummary(
                invoice,
                BillingInvoiceAdjustmentService.computeBalanceDue(
                        invoice,
                        adjustmentsByInvoice.getOrDefault(invoice.getId(), List.of()))));
    }

    @Transactional(readOnly = true)
    public InvoiceWithItems get(UUID invoiceId) {
        UUID tenantId = TenantContext.requireTenantId();
        InvoiceEntity invoice = invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        List<InvoiceItemEntity> items =
                invoiceItemRepository.findByTenantIdAndInvoiceIdOrderByLineNumberAsc(tenantId, invoiceId);
        List<InvoiceAdjustmentEntity> adjustments =
                adjustmentRepository.findByTenantIdAndInvoiceIdOrderByCreatedAtAsc(tenantId, invoiceId);
        String billingPeriodName = billingPeriodManagementService.get(invoice.getBillingPeriodId()).getName();
        String connectionNumber = serviceConnectionQueryApi
                .connectionNumbers(tenantId, List.of(invoice.getServiceConnectionId()))
                .get(invoice.getServiceConnectionId());
        String replacesInvoiceNumber = invoice.getReplacesInvoiceId() == null
                ? null
                : invoiceRepository
                        .findByTenantIdAndId(tenantId, invoice.getReplacesInvoiceId())
                        .map(InvoiceEntity::getInvoiceNumber)
                        .orElse(null);
        return new InvoiceWithItems(
                invoice, items, adjustments, billingPeriodName, connectionNumber, replacesInvoiceNumber);
    }

    public record InvoiceListSummary(InvoiceEntity invoice, BigDecimal balanceDue) {}

    public record InvoiceWithItems(
            InvoiceEntity invoice,
            List<InvoiceItemEntity> items,
            List<InvoiceAdjustmentEntity> adjustments,
            String billingPeriodName,
            String connectionNumber,
            String replacesInvoiceNumber) {}
}