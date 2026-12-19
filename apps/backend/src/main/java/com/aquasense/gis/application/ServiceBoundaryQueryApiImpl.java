package com.aquasense.gis.application;

import com.aquasense.customer.api.ServiceBoundaryQueryApi;
import com.aquasense.gis.infrastructure.ServiceBoundaryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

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
                .map(entity -> new ServiceBoundaryInfo(entity.getId(), entity.getOrganizationUnitId()));
    }
}