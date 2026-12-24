package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.InventorySerialUnitEntity;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import com.aquasense.inventory.infrastructure.MaterialRequestEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestRepository;
import com.aquasense.inventory.infrastructure.StockBalanceEntity;
import com.aquasense.inventory.infrastructure.StockBalanceRepository;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class MaterialHoldingsService {

    private static final int MAX_HOLDINGS = 100;
    private static final List<String> PENDING_RECEIPT_STATUSES =
            List.of(MaterialRequestEntity.STATUS_APPROVED, MaterialRequestEntity.STATUS_HANDED_OVER);

    private final InventoryAccessContext inventoryAccessContext;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final StockLocationRepository stockLocationRepository;
    private final StockBalanceRepository stockBalanceRepository;
    private final InventorySerialUnitRepository serialUnitRepository;
    private final MaterialRequestRepository materialRequestRepository;
    private final MaterialGovernanceAccess materialGovernanceAccess;

    public MaterialHoldingsService(
            InventoryAccessContext inventoryAccessContext,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            StockLocationRepository stockLocationRepository,
            StockBalanceRepository stockBalanceRepository,
            InventorySerialUnitRepository serialUnitRepository,
            MaterialRequestRepository materialRequestRepository,
            MaterialGovernanceAccess materialGovernanceAccess) {
        this.inventoryAccessContext = inventoryAccessContext;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.stockLocationRepository = stockLocationRepository;
        this.stockBalanceRepository = stockBalanceRepository;
        this.serialUnitRepository = serialUnitRepository;
        this.materialRequestRepository = materialRequestRepository;
        this.materialGovernanceAccess = materialGovernanceAccess;
    }

    @Transactional(readOnly = true)
    public HoldingsView listForHolder(UUID holderUserId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID viewerId = inventoryAccessContext.requireUserId(tenantId);
        UUID targetHolder = holderUserId != null ? holderUserId : viewerId;
        if (materialGovernanceAccess.visibilityScope(viewerId, tenantId)
                == MaterialGovernanceAccess.VisibilityScope.PARTICIPANT) {
            if (!targetHolder.equals(viewerId)) {
                throw new MaterialRequestSeparationOfDutiesException("Cannot view another user's material holdings");
            }
        } else if (!targetHolder.equals(viewerId)) {
            assertCanViewHolder(tenantId, viewerId, targetHolder);
        }
        var custody = stockLocationRepository.findByTenantIdAndLocationTypeAndHolderUserId(
                tenantId, StockLocationEntity.TYPE_CUSTODY, targetHolder);
        List<QuantityHolding> quantities = custody
                .map(loc -> stockBalanceRepository
                        .findPositiveCustodyBalances(
                                tenantId, targetHolder, PageRequest.of(0, MAX_HOLDINGS))
                        .getContent()
                        .stream()
                        .map(b -> new QuantityHolding(
                                b.getId().getInventoryItemId(),
                                loc.getId(),
                                b.getQuantityOnHand(),
                                b.getQuantityReserved()))
                        .toList())
                .orElse(List.of());
        List<SerialHolding> serials = custody
                .map(loc -> serialUnitRepository
                        .search(tenantId, null, null, loc.getId(), null, PageRequest.of(0, MAX_HOLDINGS))
                        .getContent()
                        .stream()
                        .filter(u -> InventorySerialUnitEntity.STATUS_IN_STOCK.equals(u.getStatus())
                                || InventorySerialUnitEntity.STATUS_RESERVED.equals(u.getStatus()))
                        .map(u -> new SerialHolding(
                                u.getId(), u.getInventoryItemId(), u.getSerialNumber(), u.getStatus()))
                        .toList())
                .orElse(List.of());
        List<String> awaitingStatuses = new java.util.ArrayList<>(PENDING_RECEIPT_STATUSES);
        awaitingStatuses.add(MaterialRequestEntity.STATUS_PARTIALLY_RECEIVED);
        List<PendingReceipt> pending = materialRequestRepository
                .findForRecipientWithStatuses(tenantId, targetHolder, awaitingStatuses)
                .stream()
                .limit(MAX_HOLDINGS)
                .map(r -> new PendingReceipt(
                        r.getId(), r.getStatus(), r.getPurpose(), r.getSourceStockLocationId(), r.getSubmittedAt()))
                .toList();
        return new HoldingsView(
                targetHolder,
                custody.map(StockLocationEntity::getId).orElse(null),
                quantities,
                serials,
                pending);
    }

    private void assertCanViewHolder(UUID tenantId, UUID viewerId, UUID holderUserId) {
        stockLocationRepository
                .findByTenantIdAndLocationTypeAndHolderUserId(
                        tenantId, StockLocationEntity.TYPE_CUSTODY, holderUserId)
                .ifPresent(loc -> unitAccessEvaluator.assertCanRead(viewerId, tenantId, loc.getOrganizationUnitId()));
    }

    public record HoldingsView(
            UUID holderUserId,
            UUID custodyStockLocationId,
            List<QuantityHolding> quantityHoldings,
            List<SerialHolding> serialHoldings,
            List<PendingReceipt> awaitingReceipt) {}

    public record QuantityHolding(
            UUID inventoryItemId, UUID stockLocationId, java.math.BigDecimal quantityOnHand, java.math.BigDecimal quantityReserved) {}

    public record SerialHolding(UUID serialUnitId, UUID inventoryItemId, String serialNumber, String status) {}

    public record PendingReceipt(
            UUID materialRequestId, String status, String purpose, UUID sourceStockLocationId, java.time.Instant submittedAt) {}
}