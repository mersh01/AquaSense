package com.aquasense.telemetry.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
class UnknownDeviceException extends RuntimeException {
    UnknownDeviceException(String externalDeviceId) {
        super("Device not registered for tenant: " + externalDeviceId);
    }
}