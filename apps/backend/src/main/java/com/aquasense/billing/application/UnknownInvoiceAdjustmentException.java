package com.aquasense.billing.application;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class UnknownInvoiceAdjustmentException extends RuntimeException {

    public UnknownInvoiceAdjustmentException(UUID adjustmentId) {
        super("Invoice adjustment not found: " + adjustmentId);
    }
}