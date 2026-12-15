package com.aquasense.customer.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class ServiceConnectionQueryService implements ServiceConnectionQueryApi {

    private final ServiceConnectionRepository connectionRepository;

    public ServiceConnectionQueryService(ServiceConnectionRepository connectionRepository) {
        this.connectionRepository = connectionRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ServiceConnectionRef> findConnection(UUID tenantId, UUID serviceConnectionId) {
        Optional<ServiceConnectionEntity> entity =
                connectionRepository.findByTenantIdAndId(tenantId, serviceConnectionId);
        return entity.map(e -> new ServiceConnectionRef(
                e.getId(), e.getCustomerId(), e.getAccountId(), e.getOrganizationUnitId(), e.getStatus()));
    }
}