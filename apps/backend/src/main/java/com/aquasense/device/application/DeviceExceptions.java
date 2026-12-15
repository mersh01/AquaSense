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

@ResponseStatus(HttpStatus.NOT_FOUND)
class ServiceConnectionNotFoundForInstallException extends RuntimeException {
    ServiceConnectionNotFoundForInstallException(UUID connectionId) {
        super("Service connection not found: " + connectionId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class ActiveDeviceInstallationException extends RuntimeException {
    ActiveDeviceInstallationException(UUID deviceId) {
        super("Device already has an active installation: " + deviceId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class ActiveConnectionInstallationException extends RuntimeException {
    ActiveConnectionInstallationException(UUID connectionId) {
        super("Connection already has an active device: " + connectionId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class DeviceInstallationNotFoundException extends RuntimeException {
    DeviceInstallationNotFoundException(UUID id) {
        super("Installation not found: " + id);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class DeviceInstallationNotActiveException extends RuntimeException {
    DeviceInstallationNotActiveException(UUID id) {
        super("Installation is not active: " + id);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class DeviceCredentialNotFoundException extends RuntimeException {
    DeviceCredentialNotFoundException(UUID id) {
        super("Device credential not found: " + id);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DeviceCredentialAlreadyRevokedException extends RuntimeException {
    DeviceCredentialAlreadyRevokedException(UUID id) {
        super("Device credential already revoked: " + id);
    }
}