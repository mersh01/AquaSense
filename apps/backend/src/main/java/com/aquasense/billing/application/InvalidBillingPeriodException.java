package com.aquasense.billing.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidBillingPeriodException extends RuntimeException {

    public InvalidBillingPeriodException(String message) {
        super(message);
    }
}