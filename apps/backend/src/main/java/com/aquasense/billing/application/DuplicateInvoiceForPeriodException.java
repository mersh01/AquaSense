package com.aquasense.billing.application;

import java.util.UUID;

public class DuplicateInvoiceForPeriodException extends RuntimeException {

    public DuplicateInvoiceForPeriodException(UUID billingPeriodId, UUID serviceConnectionId) {
        super("Invoice already issued for billing period " + billingPeriodId + " and connection " + serviceConnectionId);
    }
}