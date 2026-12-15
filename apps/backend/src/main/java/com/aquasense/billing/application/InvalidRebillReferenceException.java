package com.aquasense.billing.application;

import java.util.UUID;

public class InvalidRebillReferenceException extends RuntimeException {

    public InvalidRebillReferenceException(UUID replacesInvoiceId, String detail) {
        super("Invalid rebill reference " + replacesInvoiceId + ": " + detail);
    }
}