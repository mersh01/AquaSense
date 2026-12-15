package com.aquasense.billing.application;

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

    public BillingInvoiceQueryService(InvoiceRepository invoiceRepository, InvoiceItemRepository invoiceItemRepository) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
    }

    @Transactional(readOnly = true)
    public Page<InvoiceEntity> list(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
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
        return new InvoiceWithItems(invoice, items);
    }

    public record InvoiceWithItems(InvoiceEntity invoice, List<InvoiceItemEntity> items) {}
}