package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class StockLocationManagementService {

    private final StockLocationRepository stockLocationRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final InventoryAccessContext inventoryAccessContext;

    public StockLocationManagementService(
            StockLocationRepository stockLocationRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            InventoryAccessContext inventoryAccessContext) {
        this.stockLocationRepository = stockLocationRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.inventoryAccessContext = inventoryAccessContext;
    }

    @Transactional(readOnly = true)
    public Page<StockLocationEntity> search(
            String q, String status, UUID organizationUnitId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (organizationUnitId != null) {
            assertOrganizationReadable(tenantId, organizationUnitId);
        }
        return stockLocationRepository.search(tenantId, q, status, organizationUnitId, pageable);
    }

    @Transactional(readOnly = true)
    public StockLocationEntity get(UUID locationId) {
        UUID tenantId = TenantContext.requireTenantId();
        StockLocationEntity entity = stockLocationRepository
                .findByTenantIdAndId(tenantId, locationId)
                .orElseThrow(() -> new StockLocationNotFoundException(locationId));
        assertOrganizationReadable(tenantId, entity.getOrganizationUnitId());
        return entity;
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> locationNames(Collection<UUID> locationIds) {
        if (locationIds == null || locationIds.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.requireTenantId();
        return stockLocationRepository.findByTenantIdAndIdIn(tenantId, locationIds).stream()
                .collect(Collectors.toMap(StockLocationEntity::getId, StockLocationEntity::getName));
    }

    @Transactional
    public StockLocationEntity create(UUID organizationUnitId, String name, String code) {
        UUID tenantId = TenantContext.requireTenantId();
        assertOrganizationManageable(tenantId, organizationUnitId);
        if (stockLocationRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw new DuplicateStockLocationCodeException(code);
        }
        StockLocationEntity entity = new StockLocationEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(organizationUnitId);
        entity.setName(name);
        entity.setCode(code);
        entity.setStatus(StockLocationEntity.STATUS_ACTIVE);
        entity.setLocationType(StockLocationEntity.TYPE_WAREHOUSE);
        return stockLocationRepository.save(entity);
    }

    @Transactional
    public StockLocationEntity update(UUID locationId, String name, String status) {
        StockLocationEntity entity = get(locationId);
        UUID tenantId = TenantContext.requireTenantId();
        assertOrganizationManageable(tenantId, entity.getOrganizationUnitId());
        if (name != null) {
            entity.setName(name);
        }
        if (status != null) {
            entity.setStatus(status);
        }
        return stockLocationRepository.save(entity);
    }

    void assertOrganizationReadable(UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
    }

    private void assertOrganizationManageable(UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, organizationUnitId);
    }

    @Transactional(readOnly = true)
    public void assertManageAccess(UUID locationId) {
        UUID tenantId = TenantContext.requireTenantId();
        StockLocationEntity entity = stockLocationRepository
                .findByTenantIdAndId(tenantId, locationId)
                .orElseThrow(() -> new StockLocationNotFoundException(locationId));
        assertOrganizationManageable(tenantId, entity.getOrganizationUnitId());
    }
}