package com.aquasense.maintenance.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class WorkOrderConnectionAddressService {

    private final ServiceConnectionQueryApi connections;

    public WorkOrderConnectionAddressService(ServiceConnectionQueryApi connections) {
        this.connections = connections;
    }

    public String address(UUID tenantId, UUID organizationUnitId, UUID connectionId) {
        if (connectionId == null) {
            return null;
        }
        return connections.findConnection(tenantId, connectionId)
                .filter(connection -> organizationUnitId.equals(connection.organizationUnitId()))
                .flatMap(connection -> connections.listConnectionsForCustomer(tenantId, connection.customerId()).stream()
                        .filter(row -> connectionId.equals(row.id())
                                && organizationUnitId.equals(row.organizationUnitId()))
                        .findFirst())
                .map(ServiceConnectionQueryApi.CustomerConnectionRef::serviceAddress)
                .orElse(null);
    }
}
