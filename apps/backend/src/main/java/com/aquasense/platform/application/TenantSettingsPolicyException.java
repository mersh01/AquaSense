package com.aquasense.platform.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class TenantSettingsPolicyException extends RuntimeException {

    public TenantSettingsPolicyException(String message) {
        super(message);
    }
}