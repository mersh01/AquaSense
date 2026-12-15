package com.aquasense.billing.application;

import java.util.UUID;

public class UnknownInvoiceException extends RuntimeException {

    public UnknownInvoiceException(UUID invoiceId) {
        super("Invoice not found: " + invoiceId);
    }
}