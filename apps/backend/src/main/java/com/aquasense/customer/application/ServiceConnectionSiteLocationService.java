package com.aquasense.customer.application;

import com.aquasense.customer.api.ServiceConnectionLocationApi;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.shared.events.GeographicMapLinkLocationSavedEvent;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Service
public class ServiceConnectionSiteLocationService implements ServiceConnectionLocationApi {

    private final ServiceConnectionRepository serviceConnectionRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ServiceConnectionSiteLocationService(
            ServiceConnectionRepository serviceConnectionRepository,
            ApplicationEventPublisher eventPublisher) {
        this.serviceConnectionRepository = serviceConnectionRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ServiceConnectionMapSyncContext> findMapSyncContext(UUID tenantId, UUID serviceConnectionId) {
        return serviceConnectionRepository.findByTenantIdAndId(tenantId, serviceConnectionId).flatMap(conn -> {
            if (conn.getServiceLatitude() == null || conn.getServiceLongitude() == null) {
                return Optional.empty();
            }
            return Optional.of(new ServiceConnectionMapSyncContext(
                    conn.getId(),
                    conn.getConnectionNumber(),
                    conn.getOrganizationUnitId(),
                    conn.getServiceLatitude(),
                    conn.getServiceLongitude(),
                    conn.getServiceLocationSource(),
                    conn.getServiceLocationAccuracyMeters()));
        });
    }

    @Override
    @Transactional
    public void updateServiceLocation(
            UUID serviceConnectionId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {
        validatePointCoordinates(latitude, longitude);
        UUID tenantId = TenantContext.requireTenantId();
        var connection = serviceConnectionRepository
                .findByTenantIdAndId(tenantId, serviceConnectionId)
                .orElseThrow(() -> new ServiceConnectionNotFoundException(serviceConnectionId));
        connection.setServiceLatitude(latitude);
        connection.setServiceLongitude(longitude);
        connection.setServiceLocationSource(locationSource);
        connection.setServiceLocationAccuracyMeters(accuracyMeters);
        serviceConnectionRepository.save(connection);
        eventPublisher.publishEvent(new GeographicMapLinkLocationSavedEvent(
                tenantId,
                GeographicMapLinkLocationSavedEvent.LinkType.SERVICE_CONNECTION,
                serviceConnectionId));
    }

    private static void validatePointCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException("Service location requires latitude and longitude");
        }
        if (latitude.compareTo(BigDecimal.valueOf(-90)) < 0 || latitude.compareTo(BigDecimal.valueOf(90)) > 0) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90");
        }
        if (longitude.compareTo(BigDecimal.valueOf(-180)) < 0 || longitude.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180");
        }
    }
}