package com.aquasense.maintenance.application;

import com.aquasense.maintenance.api.WorkOrderLocationApi;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import com.aquasense.shared.events.GeographicMapLinkLocationSavedEvent;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Service
public class WorkOrderSiteLocationService implements WorkOrderLocationApi {

    private final WorkOrderRepository workOrderRepository;
    private final ApplicationEventPublisher eventPublisher;

    public WorkOrderSiteLocationService(
            WorkOrderRepository workOrderRepository, ApplicationEventPublisher eventPublisher) {
        this.workOrderRepository = workOrderRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkOrderMapSyncContext> findMapSyncContext(UUID tenantId, UUID workOrderId) {
        return workOrderRepository.findByTenantIdAndId(tenantId, workOrderId).flatMap(wo -> {
            if (wo.getSiteLatitude() == null || wo.getSiteLongitude() == null) {
                return Optional.empty();
            }
            return Optional.of(new WorkOrderMapSyncContext(
                    wo.getId(),
                    "Work order " + wo.getId().toString().substring(0, 8),
                    wo.getOrganizationUnitId(),
                    wo.getSiteLatitude(),
                    wo.getSiteLongitude(),
                    wo.getSiteLocationSource(),
                    wo.getSiteLocationAccuracyMeters()));
        });
    }

    @Override
    @Transactional
    public void updateSiteLocation(
            UUID workOrderId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {
        validatePointCoordinates(latitude, longitude);
        UUID tenantId = TenantContext.requireTenantId();
        var workOrder = workOrderRepository
                .findLockedByTenantIdAndId(tenantId, workOrderId)
                .orElseThrow(() -> new WorkOrderNotFoundException(workOrderId));
        workOrder.setSiteLatitude(latitude);
        workOrder.setSiteLongitude(longitude);
        workOrder.setSiteLocationSource(locationSource);
        workOrder.setSiteLocationAccuracyMeters(accuracyMeters);
        workOrderRepository.save(workOrder);
        eventPublisher.publishEvent(new GeographicMapLinkLocationSavedEvent(
                tenantId, GeographicMapLinkLocationSavedEvent.LinkType.WORK_ORDER, workOrderId));
    }

    private static void validatePointCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException("Site location requires latitude and longitude");
        }
        if (latitude.compareTo(BigDecimal.valueOf(-90)) < 0 || latitude.compareTo(BigDecimal.valueOf(90)) > 0) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90");
        }
        if (longitude.compareTo(BigDecimal.valueOf(-180)) < 0 || longitude.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180");
        }
    }
}