package com.aquasense.gis.application;

import com.aquasense.customer.api.ServiceBoundaryQueryApi;
import com.aquasense.gis.infrastructure.ServiceBoundaryEntity;
import com.aquasense.gis.infrastructure.ServiceBoundaryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
class ServiceBoundaryQueryApiImpl implements ServiceBoundaryQueryApi {

    private final ServiceBoundaryRepository serviceBoundaryRepository;

    ServiceBoundaryQueryApiImpl(ServiceBoundaryRepository serviceBoundaryRepository) {
        this.serviceBoundaryRepository = serviceBoundaryRepository;
    }

    @Override
    public Optional<ServiceBoundaryInfo> findByTenantAndId(UUID tenantId, UUID serviceBoundaryId) {
        return serviceBoundaryRepository
                .findByTenantIdAndId(tenantId, serviceBoundaryId)
                .map(entity -> new ServiceBoundaryInfo(entity.getId(), entity.getOrganizationUnitId(), entity.getName()));
    }

    @Override
    public Map<UUID, String> boundaryNames(UUID tenantId, Collection<UUID> serviceBoundaryIds) {
        if (serviceBoundaryIds == null || serviceBoundaryIds.isEmpty()) {
            return Map.of();
        }
        return serviceBoundaryRepository.findByTenantIdAndIdIn(tenantId, serviceBoundaryIds).stream()
                .collect(Collectors.toMap(ServiceBoundaryEntity::getId, ServiceBoundaryEntity::getName));
    }
}
