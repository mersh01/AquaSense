package com.aquasense.billing.application;

import java.util.UUID;

public class InvoiceNotAdjustableException extends RuntimeException {

    public InvoiceNotAdjustableException(UUID invoiceId) {
        super("Invoice is not open for adjustments: " + invoiceId);
    }
}