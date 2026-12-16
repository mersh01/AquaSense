package com.aquasense.customer.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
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

    @Override
    @Transactional(readOnly = true)
    public Page<ServiceConnectionRef> listConnections(UUID tenantId, Pageable pageable, String status) {
        return connectionRepository
                .search(tenantId, status, null, null, pageable)
                .map(e -> new ServiceConnectionRef(
                        e.getId(),
                        e.getCustomerId(),
                        e.getAccountId(),
                        e.getOrganizationUnitId(),
                        e.getStatus()));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> findConnectionIdsInOrganizationUnits(
            UUID tenantId, Collection<UUID> organizationUnitIds) {
        if (organizationUnitIds == null || organizationUnitIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(
                connectionRepository.findIdsByTenantIdAndOrganizationUnitIdIn(tenantId, organizationUnitIds));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> findCustomerIdsInOrganizationUnits(
            UUID tenantId, Collection<UUID> organizationUnitIds) {
        if (organizationUnitIds == null || organizationUnitIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(
                connectionRepository.findCustomerIdsByTenantIdAndOrganizationUnitIdIn(tenantId, organizationUnitIds));
    }
}