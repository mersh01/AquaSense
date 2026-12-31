package com.aquasense.gis.application;

import com.aquasense.gis.infrastructure.ServiceBoundaryEntity;
import com.aquasense.gis.infrastructure.ServiceBoundaryRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static com.aquasense.gis.application.GisExceptions.InvalidGeometryException;
import static com.aquasense.gis.application.GisExceptions.ServiceBoundaryNotFoundException;

@Service
public class ServiceBoundaryService {

    private final ServiceBoundaryRepository serviceBoundaryRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final GisAccessContext gisAccessContext;
    private final ObjectMapper objectMapper;

    public ServiceBoundaryService(
            ServiceBoundaryRepository serviceBoundaryRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            GisAccessContext gisAccessContext,
            ObjectMapper objectMapper) {
        this.serviceBoundaryRepository = serviceBoundaryRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.gisAccessContext = gisAccessContext;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Page<ServiceBoundaryEntity> search(UUID organizationUnitId, Pageable pageable) {
        return search(organizationUnitId, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ServiceBoundaryEntity> search(UUID organizationUnitId, String q, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        if (organizationUnitId != null) {
            assertOrgReadable(userId, tenantId, organizationUnitId);
        }
        return serviceBoundaryRepository.search(tenantId, organizationUnitId, q, pageable);
    }

    @Transactional(readOnly = true)
    public ServiceBoundaryEntity get(UUID boundaryId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        ServiceBoundaryEntity boundary = serviceBoundaryRepository
                .findByTenantIdAndId(tenantId, boundaryId)
                .orElseThrow(() -> new ServiceBoundaryNotFoundException(boundaryId));
        assertOrgReadable(userId, tenantId, boundary.getOrganizationUnitId());
        return boundary;
    }

    @Transactional
    public ServiceBoundaryEntity create(UUID organizationUnitId, String name, Map<String, Object> boundaryGeojson) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        assertOrgManageable(userId, tenantId, organizationUnitId);
        if (boundaryGeojson == null || boundaryGeojson.isEmpty()) {
            throw new InvalidGeometryException("boundaryGeojson is required");
        }
        JsonNode node = objectMapper.valueToTree(boundaryGeojson);
        GeoJsonGeometryValidator.validateServiceBoundary(node);

        ServiceBoundaryEntity entity = new ServiceBoundaryEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(organizationUnitId);
        entity.setName(name);
        entity.setBoundaryGeojson(boundaryGeojson);
        return serviceBoundaryRepository.save(entity);
    }

    private void assertOrgReadable(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidGeometryException("Organization unit not found in tenant");
        }
        unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
    }

    private void assertOrgManageable(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidGeometryException("Organization unit not found in tenant");
        }
        unitAccessEvaluator.assertCanManage(userId, tenantId, organizationUnitId);
    }
}