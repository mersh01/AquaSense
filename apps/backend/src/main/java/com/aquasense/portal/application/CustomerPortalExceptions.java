package com.aquasense.portal.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

public final class CustomerPortalExceptions {

    private CustomerPortalExceptions() {}

    @ResponseStatus(HttpStatus.FORBIDDEN)
    public static class CustomerPortalNotLinkedException extends RuntimeException {
        public CustomerPortalNotLinkedException() {
            super("Current user is not linked to an active customer in this tenant");
        }
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class CustomerPortalResourceNotFoundException extends RuntimeException {
        public CustomerPortalResourceNotFoundException(String resource, UUID id) {
            super(resource + " not found: " + id);
        }
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class InvalidPortalDateRangeException extends RuntimeException {
        public InvalidPortalDateRangeException(String message) {
            super(message);
        }
    }
}
