package com.aquasense.billing.application;

import java.util.UUID;

public class RebillReferenceAlreadyUsedException extends RuntimeException {

    public RebillReferenceAlreadyUsedException(UUID replacesInvoiceId) {
        super("A re-issued invoice already references cancelled invoice: " + replacesInvoiceId);
    }
}