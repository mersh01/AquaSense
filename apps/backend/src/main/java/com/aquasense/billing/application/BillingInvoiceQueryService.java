package com.aquasense.billing.application;

import com.aquasense.billing.api.UnknownInvoiceException;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentEntity;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentRepository;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceItemEntity;
import com.aquasense.billing.infrastructure.InvoiceItemRepository;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BillingInvoiceQueryService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final InvoiceAdjustmentRepository adjustmentRepository;
    private final BillingPeriodManagementService billingPeriodManagementService;

    public BillingInvoiceQueryService(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            InvoiceAdjustmentRepository adjustmentRepository,
            BillingPeriodManagementService billingPeriodManagementService) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.billingPeriodManagementService = billingPeriodManagementService;
    }

    @Transactional(readOnly = true)
    public Page<InvoiceEntity> list(UUID billingPeriodId, UUID customerId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (billingPeriodId != null && customerId != null) {
            throw new IllegalArgumentException("Specify billingPeriodId or customerId, not both");
        }
        if (billingPeriodId != null) {
            billingPeriodManagementService.get(billingPeriodId);
            return invoiceRepository.findByTenantIdAndBillingPeriodIdOrderByCreatedAtDesc(
                    tenantId, billingPeriodId, pageable);
        }
        if (customerId != null) {
            return invoiceRepository.findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
                    tenantId, customerId, pageable);
        }
        return invoiceRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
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
        return new InvoiceWithItems(invoice, items, adjustments);
    }

    public record InvoiceWithItems(
            InvoiceEntity invoice, List<InvoiceItemEntity> items, List<InvoiceAdjustmentEntity> adjustments) {}
}