package com.aquasense.device.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
class DeviceNotFoundException extends RuntimeException {
    DeviceNotFoundException(UUID id) {
        super("Device not found: " + id);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class DeviceModelNotFoundException extends RuntimeException {
    DeviceModelNotFoundException(UUID id) {
        super("Device model not found: " + id);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateDeviceSerialException extends RuntimeException {
    DuplicateDeviceSerialException(String serialNumber) {
        super("Serial number already registered: " + serialNumber);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateExternalDeviceIdException extends RuntimeException {
    DuplicateExternalDeviceIdException(String externalDeviceId) {
        super("External device id already registered: " + externalDeviceId);
    }
}