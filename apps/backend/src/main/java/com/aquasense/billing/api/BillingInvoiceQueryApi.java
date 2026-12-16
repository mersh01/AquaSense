package com.aquasense.billing.api;

import java.util.Optional;
import java.util.UUID;

public interface BillingInvoiceQueryApi {

    Optional<InvoiceLinkRef> findInvoice(UUID tenantId, UUID invoiceId);

    record InvoiceLinkRef(
            UUID id,
            UUID customerId,
            UUID serviceConnectionId,
            String invoiceNumber,
            String status) {}
}