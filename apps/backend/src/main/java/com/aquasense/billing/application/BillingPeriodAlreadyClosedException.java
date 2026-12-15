package com.aquasense.billing.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.CONFLICT)
public class BillingPeriodAlreadyClosedException extends RuntimeException {

    public BillingPeriodAlreadyClosedException(UUID billingPeriodId) {
        super("Billing period is already closed: " + billingPeriodId);
    }
}