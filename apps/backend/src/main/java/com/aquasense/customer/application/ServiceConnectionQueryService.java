package com.aquasense.customer.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ServiceConnectionRef> lockConnection(UUID tenantId, UUID serviceConnectionId) {
        return connectionRepository.findLockedByTenantIdAndId(tenantId, serviceConnectionId)
                .map(e -> new ServiceConnectionRef(
                        e.getId(), e.getCustomerId(), e.getAccountId(), e.getOrganizationUnitId(), e.getStatus()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ServiceConnectionRef> listConnections(UUID tenantId, Pageable pageable, String status) {
        return connectionRepository
                .search(tenantId, status, null, null, null, pageable)
                .map(e -> new ServiceConnectionRef(
                        e.getId(),
                        e.getCustomerId(),
                        e.getAccountId(),
                        e.getOrganizationUnitId(),
                        e.getStatus()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerConnectionRef> listConnectionsForCustomer(UUID tenantId, UUID customerId) {
        return connectionRepository
                .search(tenantId, null, customerId, null, null, PageRequest.of(0, 200, Sort.by("createdAt").ascending()))
                .getContent()
                .stream()
                .map(e -> new CustomerConnectionRef(
                        e.getId(),
                        e.getCustomerId(),
                        e.getAccountId(),
                        e.getOrganizationUnitId(),
                        e.getConnectionNumber(),
                        e.getServiceType(),
                        e.getStatus(),
                        e.getServiceAddress(),
                        e.getInstalledAt()))
                .toList();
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

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> connectionNumbers(UUID tenantId, Collection<UUID> connectionIds) {
        if (connectionIds == null || connectionIds.isEmpty()) {
            return Map.of();
        }
        return connectionRepository.findByTenantIdAndIdIn(tenantId, connectionIds).stream()
                .collect(Collectors.toMap(ServiceConnectionEntity::getId, ServiceConnectionEntity::getConnectionNumber));
    }
}