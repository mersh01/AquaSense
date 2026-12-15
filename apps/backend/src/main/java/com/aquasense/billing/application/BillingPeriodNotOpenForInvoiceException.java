package com.aquasense.billing.application;

import java.util.UUID;

public class BillingPeriodNotOpenForInvoiceException extends RuntimeException {

    public BillingPeriodNotOpenForInvoiceException(UUID billingPeriodId) {
        super("Billing period is not open for invoice issuance: " + billingPeriodId);
    }
}