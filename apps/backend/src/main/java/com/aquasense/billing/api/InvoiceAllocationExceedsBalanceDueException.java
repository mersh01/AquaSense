package com.aquasense.billing.api;

import java.math.BigDecimal;
import java.util.UUID;

public class InvoiceAllocationExceedsBalanceDueException extends RuntimeException {

    public InvoiceAllocationExceedsBalanceDueException(UUID invoiceId, BigDecimal balanceDue) {
        super("Allocation exceeds invoice balance due " + balanceDue + " for invoice " + invoiceId);
    }
}