package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionStatusChangeRequestEntity;

public record ServiceConnectionUpdateResult(
        ServiceConnectionEntity connection,
        ServiceConnectionStatusChangeRequestEntity pendingStatusChangeRequest) {

    public static ServiceConnectionUpdateResult applied(ServiceConnectionEntity connection) {
        return new ServiceConnectionUpdateResult(connection, null);
    }

    public static ServiceConnectionUpdateResult pending(
            ServiceConnectionEntity connection, ServiceConnectionStatusChangeRequestEntity request) {
        return new ServiceConnectionUpdateResult(connection, request);
    }
}