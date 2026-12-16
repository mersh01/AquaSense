package com.aquasense.platform.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
public class TenantQuotaExceededException extends RuntimeException {

    public TenantQuotaExceededException(String message) {
        super(message);
    }
}