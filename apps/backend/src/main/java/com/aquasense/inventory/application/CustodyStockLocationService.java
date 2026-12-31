package com.aquasense.inventory.application;

import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CustodyStockLocationService {

    private final StockLocationRepository stockLocationRepository;
    private final StockLocationManagementService stockLocationManagementService;
    private final TenantMembershipApi tenantMembershipApi;

    public CustodyStockLocationService(
            StockLocationRepository stockLocationRepository,
            StockLocationManagementService stockLocationManagementService,
            TenantMembershipApi tenantMembershipApi) {
        this.stockLocationRepository = stockLocationRepository;
        this.stockLocationManagementService = stockLocationManagementService;
        this.tenantMembershipApi = tenantMembershipApi;
    }

    @Transactional
    public StockLocationEntity ensureCustodyLocation(UUID organizationUnitId, UUID holderUserId) {
        UUID tenantId = TenantContext.requireTenantId();
        stockLocationManagementService.assertOrganizationReadable(tenantId, organizationUnitId);
        return ensureCustodyLocationForMember(organizationUnitId, holderUserId);
    }

    @Transactional
    public StockLocationEntity ensureCustodyLocationForMember(UUID organizationUnitId, UUID holderUserId) {
        UUID tenantId = TenantContext.requireTenantId();
        if (!tenantMembershipApi.hasActiveMembership(holderUserId, tenantId)) {
            throw new IllegalArgumentException("Holder is not an active tenant member");
        }
        return stockLocationRepository
                .findByTenantIdAndLocationTypeAndHolderUserId(
                        tenantId, StockLocationEntity.TYPE_CUSTODY, holderUserId)
                .orElseGet(() -> createCustodyLocation(tenantId, organizationUnitId, holderUserId));
    }

    private StockLocationEntity createCustodyLocation(UUID tenantId, UUID organizationUnitId, UUID holderUserId) {
        String code = "CUSTODY-" + holderUserId.toString().substring(0, 8).toUpperCase();
        if (stockLocationRepository.existsByTenantIdAndCode(tenantId, code)) {
            code = "CUSTODY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }
        StockLocationEntity entity = new StockLocationEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(organizationUnitId);
        entity.setName("Personal custody");
        entity.setCode(code);
        entity.setStatus(StockLocationEntity.STATUS_ACTIVE);
        entity.setLocationType(StockLocationEntity.TYPE_CUSTODY);
        entity.setHolderUserId(holderUserId);
        return stockLocationRepository.save(entity);
    }
}