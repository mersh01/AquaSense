package com.aquasense.billing.application;

import java.util.UUID;

public class InvoiceHasPaymentsException extends RuntimeException {

    public InvoiceHasPaymentsException(UUID invoiceId) {
        super("Invoice cannot be cancelled because payments were recorded: " + invoiceId);
    }
}