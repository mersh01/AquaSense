package com.aquasense.device.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceInstallLocationApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.device.api.FieldInstallationApi;
import com.aquasense.device.infrastructure.DeviceInstallationEntity;
import com.aquasense.device.infrastructure.DeviceInstallationRepository;
import com.aquasense.device.infrastructure.DeviceRepository;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.aquasense.device.application.DeviceInstallationManagementService.STATUS_ACTIVE;

@Service
public class FieldInstallationService implements FieldInstallationApi {

    private final DeviceInstallationRepository installations;
    private final DeviceRepository devices;
    private final DeviceQueryApi queries;
    private final DeviceInstallationManagementService management;
    private final DeviceInstallLocationApi locations;
    private final ServiceConnectionQueryApi connections;
    private final DeviceAccessContext access;
    private final OrganizationUnitAccessEvaluator scope;

    public FieldInstallationService(
            DeviceInstallationRepository installations,
            DeviceRepository devices,
            DeviceQueryApi queries,
            DeviceInstallationManagementService management,
            DeviceInstallLocationApi locations,
            ServiceConnectionQueryApi connections,
            DeviceAccessContext access,
            OrganizationUnitAccessEvaluator scope) {
        this.installations = installations;
        this.devices = devices;
        this.queries = queries;
        this.management = management;
        this.locations = locations;
        this.connections = connections;
        this.access = access;
        this.scope = scope;
    }

    @Override
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    @Transactional(readOnly = true)
    public UUID activeDevice(UUID serviceConnectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        var connection = connections.findConnection(tenantId, serviceConnectionId)
                .orElseThrow(() -> new ServiceConnectionNotFoundForInstallException(serviceConnectionId));
        scope.assertCanRead(access.requireUserId(tenantId), tenantId, connection.organizationUnitId());
        return installations.findByTenantIdAndServiceConnectionIdAndInstallationStatus(
                        tenantId, serviceConnectionId, STATUS_ACTIVE)
                .map(DeviceInstallationEntity::getDeviceId)
                .orElse(null);
    }

    @Override
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    @Transactional(readOnly = true)
    public void validateAvailable(UUID deviceId, String serialNumber) {
        if (deviceId == null || serialNumber == null || serialNumber.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Device and serial number are required");
        }
        var meter = queries.findAvailableMeters(Set.of(deviceId)).get(deviceId);
        if (meter == null || !serialNumber.equals(meter.serialNumber())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Meter is not available for installation");
        }
    }

    @Override
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.install') "
            + "and @permissionAuthorizer.hasTenantPermission('device.update')")
    @Transactional
    public void install(
            UUID serviceConnectionId,
            UUID deviceId,
            String serialNumber,
            UUID expectedOldDeviceId,
            String notes,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal accuracyMeters) {
        UUID tenantId = TenantContext.requireTenantId();
        var connection = connections.lockConnection(tenantId, serviceConnectionId)
                .orElseThrow(() -> new ServiceConnectionNotFoundForInstallException(serviceConnectionId));
        scope.assertCanManage(access.requireUserId(tenantId), tenantId, connection.organizationUnitId());
        if (notes != null && notes.length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Installation notes exceed 2000 characters");
        }
        if (accuracyMeters != null && (accuracyMeters.signum() < 0
                || accuracyMeters.compareTo(new BigDecimal("99999999.99")) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid GPS accuracy");
        }
        devices.findForUpdate(tenantId, deviceId).orElseThrow(() -> new DeviceNotFoundException(deviceId));
        validateAvailable(deviceId, serialNumber);
        var current = installations.findLockedByTenantIdAndServiceConnectionIdAndInstallationStatus(
                tenantId, serviceConnectionId, STATUS_ACTIVE);
        if (!Objects.equals(expectedOldDeviceId, current.map(DeviceInstallationEntity::getDeviceId).orElse(null))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The active meter on this connection changed");
        }
        if (current.isPresent()) {
            // Preserve the original notes and release the active-connection unique index before inserting.
            management.remove(current.get().getId(), null);
            installations.flush();
        }
        management.install(deviceId, serviceConnectionId, notes);
        locations.updateInstallLocation(deviceId, latitude, longitude, "GPS", accuracyMeters);
    }

}
