package com.aquasense.billing.api;

import java.util.UUID;

public class InvoiceNotPayableForPaymentException extends RuntimeException {

    public InvoiceNotPayableForPaymentException(UUID invoiceId) {
        super("Invoice is not open for payment: " + invoiceId);
    }
}