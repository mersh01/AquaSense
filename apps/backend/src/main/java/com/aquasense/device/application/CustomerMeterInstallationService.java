package com.aquasense.device.application;

import com.aquasense.device.api.CustomerMeterInstallationApi;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CustomerMeterInstallationService implements CustomerMeterInstallationApi {

    private final EntityManager em;

    public CustomerMeterInstallationService(EntityManager em) {
        this.em = em;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Meter> activeByConnection(Collection<UUID> connectionIds) {
        if (connectionIds.isEmpty()) return Map.of();
        // Location belongs to the device, not the installation. Suppress it after a move:
        // it may still refer to a previous customer's premises.
        return em.createQuery("""
                        select i.serviceConnectionId, i.id, d.id, d.serialNumber, d.externalDeviceId,
                               m.manufacturer, m.modelName, d.status, i.installationStatus, i.installedAt,
                               case when prior.id is null then d.installLatitude else null end,
                               case when prior.id is null then d.installLongitude else null end
                        from DeviceInstallationEntity i
                        join DeviceEntity d on d.tenantId = i.tenantId and d.id = i.deviceId
                        join DeviceModelEntity m on m.id = d.deviceModelId
                        left join DeviceInstallationEntity prior on prior.tenantId = i.tenantId
                             and prior.deviceId = d.id and prior.serviceConnectionId <> i.serviceConnectionId
                        where i.tenantId = :tenant and i.serviceConnectionId in :connections
                          and i.installationStatus = :active and i.removedAt is null
                        """, Meter.class)
                .setParameter("tenant", TenantContext.requireTenantId())
                .setParameter("connections", connectionIds)
                .setParameter("active", DeviceInstallationManagementService.STATUS_ACTIVE)
                .getResultList().stream().distinct()
                .collect(Collectors.toMap(Meter::serviceConnectionId, Function.identity()));
    }
}
