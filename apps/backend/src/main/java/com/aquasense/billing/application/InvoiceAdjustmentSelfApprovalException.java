package com.aquasense.billing.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
public class InvoiceAdjustmentSelfApprovalException extends RuntimeException {

    public InvoiceAdjustmentSelfApprovalException() {
        super("The approver cannot be the same user who created the adjustment");
    }
}