package com.aquasense.platform.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class UnknownBillingPeriodException extends RuntimeException {

    public UnknownBillingPeriodException(UUID billingPeriodId) {
        super("Billing period not found: " + billingPeriodId);
    }
}