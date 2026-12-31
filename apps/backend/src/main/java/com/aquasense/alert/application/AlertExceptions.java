package com.aquasense.alert.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

public final class AlertExceptions {

    private AlertExceptions() {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class AlertNotFoundException extends RuntimeException {
        public AlertNotFoundException(UUID alertId) {
            super("Alert not found: " + alertId);
        }
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class InvalidAlertTransitionException extends RuntimeException {
        public InvalidAlertTransitionException(String message) {
            super(message);
        }
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class InvalidAlertTargetException extends RuntimeException {
        public InvalidAlertTargetException(String message) {
            super(message);
        }
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class InvalidAlertAssigneeException extends RuntimeException {
        public InvalidAlertAssigneeException(UUID userId) {
            super("User is not an active member of this tenant: " + userId);
        }
    }
}
