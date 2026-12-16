package com.aquasense.billing.application;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class InvoiceAdjustmentNotPendingException extends RuntimeException {

    public InvoiceAdjustmentNotPendingException(UUID adjustmentId) {
        super("Invoice adjustment is not pending approval: " + adjustmentId);
    }
}