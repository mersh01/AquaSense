package com.aquasense.billing.application;

import com.aquasense.billing.api.BillingInvoiceQueryApi;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class BillingInvoiceQueryApiService implements BillingInvoiceQueryApi {

    private final InvoiceRepository invoiceRepository;

    public BillingInvoiceQueryApiService(InvoiceRepository invoiceRepository) {
        this.invoiceRepository = invoiceRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InvoiceLinkRef> findInvoice(UUID tenantId, UUID invoiceId) {
        return invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .map(BillingInvoiceQueryApiService::toRef);
    }

    private static InvoiceLinkRef toRef(InvoiceEntity invoice) {
        return new InvoiceLinkRef(
                invoice.getId(),
                invoice.getCustomerId(),
                invoice.getServiceConnectionId(),
                invoice.getInvoiceNumber(),
                invoice.getStatus());
    }
}