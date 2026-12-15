package com.aquasense.billing.application;

import java.util.UUID;

public class InvoiceAlreadyCancelledException extends RuntimeException {

    public InvoiceAlreadyCancelledException(UUID invoiceId) {
        super("Invoice is already cancelled: " + invoiceId);
    }
}