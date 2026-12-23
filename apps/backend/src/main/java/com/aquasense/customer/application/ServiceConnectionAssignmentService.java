package com.aquasense.customer.application;

import com.aquasense.customer.api.ServiceBoundaryQueryApi;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionOrganizationAssignmentHistoryEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionOrganizationAssignmentHistoryRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionServiceAreaAssignmentHistoryEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionServiceAreaAssignmentHistoryRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class ServiceConnectionAssignmentService {

    private final ServiceConnectionRepository connectionRepository;
    private final ServiceConnectionOrganizationAssignmentHistoryRepository organizationAssignmentHistoryRepository;
    private final ServiceConnectionServiceAreaAssignmentHistoryRepository serviceAreaAssignmentHistoryRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final ServiceBoundaryQueryApi serviceBoundaryQueryApi;
    private final CustomerAccessContext accessContext;

    public ServiceConnectionAssignmentService(
            ServiceConnectionRepository connectionRepository,
            ServiceConnectionOrganizationAssignmentHistoryRepository organizationAssignmentHistoryRepository,
            ServiceConnectionServiceAreaAssignmentHistoryRepository serviceAreaAssignmentHistoryRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            ServiceBoundaryQueryApi serviceBoundaryQueryApi,
            CustomerAccessContext accessContext) {
        this.connectionRepository = connectionRepository;
        this.organizationAssignmentHistoryRepository = organizationAssignmentHistoryRepository;
        this.serviceAreaAssignmentHistoryRepository = serviceAreaAssignmentHistoryRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.serviceBoundaryQueryApi = serviceBoundaryQueryApi;
        this.accessContext = accessContext;
    }

    @Transactional
    public void recordInitialOrganizationAssignment(ServiceConnectionEntity connection) {
        if (organizationAssignmentHistoryRepository
                .findByTenantIdAndConnectionIdAndEffectiveUntilIsNull(
                        connection.getTenantId(), connection.getId())
                .isPresent()) {
            return;
        }
        ServiceConnectionOrganizationAssignmentHistoryEntity period =
                new ServiceConnectionOrganizationAssignmentHistoryEntity();
        period.setTenantId(connection.getTenantId());
        period.setConnectionId(connection.getId());
        period.setOrganizationUnitId(connection.getOrganizationUnitId());
        Instant assignmentStart = connection.getInstalledAt();
        if (assignmentStart == null) {
            assignmentStart = connection.getCreatedAt() != null ? connection.getCreatedAt() : Instant.now();
        }
        period.setEffectiveFrom(assignmentStart);
        organizationAssignmentHistoryRepository.save(period);
    }

    @Transactional(readOnly = true)
    public List<ServiceConnectionOrganizationAssignmentHistoryEntity> listOrganizationAssignmentHistory(
            UUID connectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        requireConnection(tenantId, connectionId);
        return organizationAssignmentHistoryRepository.findByTenantIdAndConnectionIdOrderByEffectiveFromAsc(
                tenantId, connectionId);
    }

    @Transactional(readOnly = true)
    public List<ServiceConnectionServiceAreaAssignmentHistoryEntity> listServiceAreaAssignmentHistory(
            UUID connectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        requireConnection(tenantId, connectionId);
        return serviceAreaAssignmentHistoryRepository.findByTenantIdAndConnectionIdOrderByEffectiveFromAsc(
                tenantId, connectionId);
    }

    @Transactional(readOnly = true)
    public AssignmentSnapshot resolveAssignmentsAt(UUID connectionId, Instant effectiveAt) {
        UUID tenantId = TenantContext.requireTenantId();
        if (effectiveAt == null) {
            throw new InvalidServiceConnectionAssignmentException("effectiveAt is required");
        }
        requireConnection(tenantId, connectionId);
        UUID organizationUnitId = resolveOrganizationAt(tenantId, connectionId, effectiveAt).orElse(null);
        UUID serviceBoundaryId = resolveServiceAreaAt(tenantId, connectionId, effectiveAt).orElse(null);
        return new AssignmentSnapshot(connectionId, effectiveAt, organizationUnitId, serviceBoundaryId);
    }

    @Transactional
    public ServiceConnectionEntity transferOrganizationUnit(
            UUID connectionId, UUID targetOrganizationUnitId, Instant effectiveFrom, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        if (targetOrganizationUnitId == null) {
            throw new InvalidServiceConnectionAssignmentException("targetOrganizationUnitId is required");
        }
        if (effectiveFrom == null) {
            throw new InvalidServiceConnectionAssignmentException("effectiveFrom is required");
        }
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, targetOrganizationUnitId)) {
            throw new InvalidOrganizationUnitException(targetOrganizationUnitId);
        }

        ServiceConnectionEntity connection = requireConnection(tenantId, connectionId);
        UUID userId = accessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, connection.getOrganizationUnitId());
        unitAccessEvaluator.assertCanManage(userId, tenantId, targetOrganizationUnitId);

        if (targetOrganizationUnitId.equals(connection.getOrganizationUnitId())) {
            throw new InvalidServiceConnectionAssignmentException(
                    "Target organization unit must differ from current assignment");
        }

        ServiceConnectionOrganizationAssignmentHistoryEntity openPeriod =
                organizationAssignmentHistoryRepository
                        .findByTenantIdAndConnectionIdAndEffectiveUntilIsNull(tenantId, connectionId)
                        .orElseThrow(() ->
                                new InvalidServiceConnectionAssignmentException(
                                        "No open organization assignment for connection"));
        if (!effectiveFrom.isAfter(openPeriod.getEffectiveFrom())) {
            throw new InvalidServiceConnectionAssignmentException(
                    "effectiveFrom must be after the current organization assignment start");
        }

        openPeriod.setEffectiveUntil(effectiveFrom);
        openPeriod.setAssignedByUserId(userId);
        organizationAssignmentHistoryRepository.saveAndFlush(openPeriod);

        ServiceConnectionOrganizationAssignmentHistoryEntity nextPeriod =
                new ServiceConnectionOrganizationAssignmentHistoryEntity();
        nextPeriod.setTenantId(tenantId);
        nextPeriod.setConnectionId(connectionId);
        nextPeriod.setOrganizationUnitId(targetOrganizationUnitId);
        nextPeriod.setEffectiveFrom(effectiveFrom);
        nextPeriod.setAssignmentReason(normalizeReason(reason));
        nextPeriod.setAssignedByUserId(userId);
        organizationAssignmentHistoryRepository.save(nextPeriod);

        connection.setOrganizationUnitId(targetOrganizationUnitId);
        return connectionRepository.save(connection);
    }

    @Transactional
    public ServiceConnectionEntity assignServiceArea(
            UUID connectionId, UUID serviceBoundaryId, Instant effectiveFrom, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        if (effectiveFrom == null) {
            throw new InvalidServiceConnectionAssignmentException("effectiveFrom is required");
        }

        ServiceConnectionEntity connection = requireConnection(tenantId, connectionId);
        UUID userId = accessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, connection.getOrganizationUnitId());

        if (serviceBoundaryId != null) {
            ServiceBoundaryQueryApi.ServiceBoundaryInfo boundary = serviceBoundaryQueryApi
                    .findByTenantAndId(tenantId, serviceBoundaryId)
                    .orElseThrow(() -> new ServiceBoundaryNotFoundForAssignmentException(serviceBoundaryId));
            if (!organizationHierarchyApi.isSameOrDescendant(
                    tenantId, connection.getOrganizationUnitId(), boundary.organizationUnitId())) {
                throw new InvalidServiceConnectionAssignmentException(
                        "Service boundary organization unit must be within the connection organization subtree");
            }
        }

        if (Objects.equals(serviceBoundaryId, connection.getServiceBoundaryId())) {
            throw new InvalidServiceConnectionAssignmentException(
                    "Target service area must differ from current assignment");
        }

        var openOptional =
                serviceAreaAssignmentHistoryRepository.findByTenantIdAndConnectionIdAndEffectiveUntilIsNull(
                        tenantId, connectionId);
        if (openOptional.isPresent()) {
            ServiceConnectionServiceAreaAssignmentHistoryEntity openPeriod = openOptional.get();
            if (!effectiveFrom.isAfter(openPeriod.getEffectiveFrom())) {
                throw new InvalidServiceConnectionAssignmentException(
                        "effectiveFrom must be after the current service area assignment start");
            }
            if (Objects.equals(serviceBoundaryId, openPeriod.getServiceBoundaryId())) {
                throw new InvalidServiceConnectionAssignmentException(
                        "Target service area must differ from current assignment");
            }
            openPeriod.setEffectiveUntil(effectiveFrom);
            openPeriod.setAssignedByUserId(userId);
            serviceAreaAssignmentHistoryRepository.saveAndFlush(openPeriod);
        }

        ServiceConnectionServiceAreaAssignmentHistoryEntity nextPeriod =
                new ServiceConnectionServiceAreaAssignmentHistoryEntity();
        nextPeriod.setTenantId(tenantId);
        nextPeriod.setConnectionId(connectionId);
        nextPeriod.setServiceBoundaryId(serviceBoundaryId);
        nextPeriod.setEffectiveFrom(effectiveFrom);
        nextPeriod.setAssignmentReason(normalizeReason(reason));
        nextPeriod.setAssignedByUserId(userId);
        serviceAreaAssignmentHistoryRepository.save(nextPeriod);

        connection.setServiceBoundaryId(serviceBoundaryId);
        return connectionRepository.save(connection);
    }

    private java.util.Optional<UUID> resolveOrganizationAt(UUID tenantId, UUID connectionId, Instant at) {
        return organizationAssignmentHistoryRepository
                .findEffectiveAt(tenantId, connectionId, at)
                .stream()
                .findFirst()
                .map(ServiceConnectionOrganizationAssignmentHistoryEntity::getOrganizationUnitId);
    }

    private java.util.Optional<UUID> resolveServiceAreaAt(UUID tenantId, UUID connectionId, Instant at) {
        return serviceAreaAssignmentHistoryRepository
                .findEffectiveAt(tenantId, connectionId, at)
                .stream()
                .findFirst()
                .map(ServiceConnectionServiceAreaAssignmentHistoryEntity::getServiceBoundaryId);
    }

    private ServiceConnectionEntity requireConnection(UUID tenantId, UUID connectionId) {
        return connectionRepository
                .findByTenantIdAndId(tenantId, connectionId)
                .orElseThrow(() -> new ServiceConnectionNotFoundException(connectionId));
    }

    private static String normalizeReason(String reason) {
        if (reason == null) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record AssignmentSnapshot(
            UUID connectionId, Instant effectiveAt, UUID organizationUnitId, UUID serviceBoundaryId) {}
}