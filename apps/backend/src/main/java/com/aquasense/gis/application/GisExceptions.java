package com.aquasense.gis.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

public final class GisExceptions {

    private GisExceptions() {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class GeographicAssetNotFoundException extends RuntimeException {
        public GeographicAssetNotFoundException(UUID assetId) {
            super("Geographic asset not found: " + assetId);
        }
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class ServiceBoundaryNotFoundException extends RuntimeException {
        public ServiceBoundaryNotFoundException(UUID boundaryId) {
            super("Service boundary not found: " + boundaryId);
        }
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class InvalidGeometryException extends RuntimeException {
        public InvalidGeometryException(String message) {
            super(message);
        }
    }
}