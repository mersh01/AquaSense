package com.aquasense.billing.api;

import java.math.BigDecimal;
import java.util.UUID;

public class InvoicePaidAmountReversalExceedsException extends RuntimeException {

    public InvoicePaidAmountReversalExceedsException(UUID invoiceId, BigDecimal paidAmount) {
        super("Reversal exceeds paid amount " + paidAmount + " for invoice " + invoiceId);
    }
}