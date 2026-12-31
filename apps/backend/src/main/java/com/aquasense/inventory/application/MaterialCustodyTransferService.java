package com.aquasense.inventory.application;

import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitEntity;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import com.aquasense.inventory.infrastructure.MaterialCustodyTransferEntity;
import com.aquasense.inventory.infrastructure.MaterialCustodyTransferLineEntity;
import com.aquasense.inventory.infrastructure.MaterialCustodyTransferLineRepository;
import com.aquasense.inventory.infrastructure.MaterialCustodyTransferRepository;
import com.aquasense.inventory.infrastructure.MaterialEventEntity;
import com.aquasense.inventory.infrastructure.MaterialEventRepository;
import com.aquasense.inventory.infrastructure.MaterialRequestLineEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestLineRepository;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class MaterialCustodyTransferService {

    public record TransferLine(UUID inventoryItemId, UUID serialUnitId, BigDecimal quantity) {}

    public record TransferView(MaterialCustodyTransferEntity transfer, List<MaterialCustodyTransferLineEntity> lines) {}

    private final MaterialCustodyTransferRepository transferRepository;
    private final MaterialCustodyTransferLineRepository lineRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventorySerialUnitRepository serialUnitRepository;
    private final StockLocationRepository stockLocationRepository;
    private final StockMovementService stockMovementService;
    private final CustodyStockLocationService custodyStockLocationService;
    private final TenantMembershipApi tenantMembershipApi;
    private final InventoryAccessContext inventoryAccessContext;
    private final MaterialGovernanceAccess materialGovernanceAccess;
    private final MaterialEventRepository materialEventRepository;
    private final MaterialRequestLineRepository materialRequestLineRepository;

    public MaterialCustodyTransferService(
            MaterialCustodyTransferRepository transferRepository,
            MaterialCustodyTransferLineRepository lineRepository,
            InventoryItemRepository inventoryItemRepository,
            InventorySerialUnitRepository serialUnitRepository,
            StockLocationRepository stockLocationRepository,
            StockMovementService stockMovementService,
            CustodyStockLocationService custodyStockLocationService,
            TenantMembershipApi tenantMembershipApi,
            InventoryAccessContext inventoryAccessContext,
            MaterialGovernanceAccess materialGovernanceAccess,
            MaterialEventRepository materialEventRepository,
            MaterialRequestLineRepository materialRequestLineRepository) {
        this.transferRepository = transferRepository;
        this.lineRepository = lineRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.serialUnitRepository = serialUnitRepository;
        this.stockLocationRepository = stockLocationRepository;
        this.stockMovementService = stockMovementService;
        this.custodyStockLocationService = custodyStockLocationService;
        this.tenantMembershipApi = tenantMembershipApi;
        this.inventoryAccessContext = inventoryAccessContext;
        this.materialGovernanceAccess = materialGovernanceAccess;
        this.materialEventRepository = materialEventRepository;
        this.materialRequestLineRepository = materialRequestLineRepository;
    }

    @Transactional(readOnly = true)
    public Page<MaterialCustodyTransferEntity> list(String status, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        return switch (materialGovernanceAccess.visibilityScope(userId, tenantId)) {
            case TENANT -> transferRepository.search(tenantId, status, pageable);
            case PARTICIPANT -> transferRepository.searchForParticipant(tenantId, userId, status, pageable);
            case ORGANIZATION -> {
                List<UUID> units = materialGovernanceAccess.readableOrganizationUnits(userId, tenantId);
                if (units.isEmpty()) {
                    yield transferRepository.searchForParticipant(tenantId, userId, status, pageable);
                }
                yield transferRepository.searchForOrganization(tenantId, userId, units, status, pageable);
            }
        };
    }

    @Transactional(readOnly = true)
    public TransferView getView(UUID transferId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        MaterialCustodyTransferEntity transfer = transferRepository
                .findByTenantIdAndId(tenantId, transferId)
                .orElseThrow(() -> new MaterialCustodyTransferNotFoundException(transferId));
        assertCanView(userId, tenantId, transfer);
        return new TransferView(
                transfer, lineRepository.findByTenantIdAndTransferIdOrderByIdAsc(tenantId, transferId));
    }

    @Transactional
    public TransferView submit(UUID toUserId, String notes, List<TransferLine> lines) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID fromUserId = inventoryAccessContext.requireUserId(tenantId);
        if (toUserId == null || fromUserId.equals(toUserId)) {
            throw new MaterialRequestSeparationOfDutiesException("Choose another tenant member to receive the transfer");
        }
        if (!tenantMembershipApi.hasActiveMembership(toUserId, tenantId)) {
            throw new IllegalArgumentException("Recipient is not an active tenant member");
        }
        if (lines == null || lines.isEmpty()) {
            throw new InvalidMaterialRequestLineException("At least one transfer line is required");
        }
        Set<UUID> serials = new HashSet<>();
        for (TransferLine line : lines) {
            if (line.serialUnitId() != null && !serials.add(line.serialUnitId())) {
                throw new InvalidMaterialRequestLineException("The same serial unit cannot be transferred twice");
            }
        }
        StockLocationEntity fromCustody = stockLocationRepository
                .findByTenantIdAndLocationTypeAndHolderUserId(tenantId, StockLocationEntity.TYPE_CUSTODY, fromUserId)
                .orElseThrow(() -> new InvalidMaterialRequestStateException("You have no material in custody to transfer"));

        MaterialCustodyTransferEntity transfer = new MaterialCustodyTransferEntity();
        transfer.setTenantId(tenantId);
        transfer.setFromUserId(fromUserId);
        transfer.setToUserId(toUserId);
        transfer.setOrganizationUnitId(fromCustody.getOrganizationUnitId());
        transfer.setStatus(MaterialCustodyTransferEntity.STATUS_PENDING);
        transfer.setNotes(blankToNull(notes));
        transfer = transferRepository.save(transfer);

        for (TransferLine line : lines) {
            reserveLine(tenantId, fromCustody, line);
            MaterialCustodyTransferLineEntity entity = new MaterialCustodyTransferLineEntity();
            entity.setTenantId(tenantId);
            entity.setTransferId(transfer.getId());
            entity.setInventoryItemId(line.inventoryItemId());
            entity.setSerialUnitId(line.serialUnitId());
            entity.setQuantity(line.quantity());
            lineRepository.save(entity);
        }

        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_CUSTODY_TRANSFER_SUBMITTED,
                fromUserId,
                fromCustody.getId(),
                Map.of("toUserId", toUserId.toString(), "transferId", transfer.getId().toString()));
        return getView(transfer.getId());
    }

    @Transactional
    public TransferView accept(UUID transferId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID actorUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialCustodyTransferEntity transfer = requirePending(tenantId, transferId);
        if (!transfer.getToUserId().equals(actorUserId)) {
            throw new MaterialRequestSeparationOfDutiesException("Only the designated recipient can accept this transfer");
        }
        StockLocationEntity fromCustody = requireCustody(tenantId, transfer.getFromUserId());
        StockLocationEntity toCustody = custodyStockLocationService.ensureCustodyLocationForMember(
                transfer.getOrganizationUnitId(), transfer.getToUserId());
        List<MaterialCustodyTransferLineEntity> lines =
                lineRepository.findByTenantIdAndTransferIdOrderByIdAsc(tenantId, transferId);
        String reference = "MCT-" + transferId;
        for (MaterialCustodyTransferLineEntity line : lines) {
            moveAcceptedLine(tenantId, fromCustody, toCustody, transfer, line, reference);
        }
        transfer.setStatus(MaterialCustodyTransferEntity.STATUS_ACCEPTED);
        transfer.setDecidedAt(Instant.now());
        transfer.setDecidedByUserId(actorUserId);
        transferRepository.save(transfer);
        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_CUSTODY_TRANSFER_ACCEPTED,
                actorUserId,
                toCustody.getId(),
                Map.of("transferId", transferId.toString(), "fromUserId", transfer.getFromUserId().toString()));
        return getView(transferId);
    }

    @Transactional
    public TransferView reject(UUID transferId, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID actorUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialCustodyTransferEntity transfer = requirePending(tenantId, transferId);
        if (!transfer.getToUserId().equals(actorUserId)) {
            throw new MaterialRequestSeparationOfDutiesException("Only the designated recipient can reject this transfer");
        }
        releaseReservations(tenantId, transfer);
        transfer.setStatus(MaterialCustodyTransferEntity.STATUS_REJECTED);
        transfer.setRejectionReason(blankToNull(reason));
        transfer.setDecidedAt(Instant.now());
        transfer.setDecidedByUserId(actorUserId);
        transferRepository.save(transfer);
        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_CUSTODY_TRANSFER_REJECTED,
                actorUserId,
                null,
                Map.of("transferId", transferId.toString(), "reason", reason == null ? "" : reason));
        return getView(transferId);
    }

    @Transactional
    public TransferView cancel(UUID transferId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID actorUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialCustodyTransferEntity transfer = requirePending(tenantId, transferId);
        if (!transfer.getFromUserId().equals(actorUserId)) {
            throw new MaterialRequestSeparationOfDutiesException("Only the sender can cancel a pending transfer");
        }
        releaseReservations(tenantId, transfer);
        transfer.setStatus(MaterialCustodyTransferEntity.STATUS_CANCELLED);
        transfer.setDecidedAt(Instant.now());
        transfer.setDecidedByUserId(actorUserId);
        transferRepository.save(transfer);
        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_CUSTODY_TRANSFER_CANCELLED,
                actorUserId,
                null,
                Map.of("transferId", transferId.toString()));
        return getView(transferId);
    }

    private void reserveLine(UUID tenantId, StockLocationEntity fromCustody, TransferLine line) {
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, line.inventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(line.inventoryItemId()));
        if (!InventoryItemEntity.STATUS_ACTIVE.equals(item.getStatus())) {
            throw new InactiveInventoryResourceException("Inventory item is not active");
        }
        if (item.isTracksSerial()) {
            if (line.serialUnitId() == null
                    || line.quantity() == null
                    || line.quantity().compareTo(BigDecimal.ONE) != 0) {
                throw new InvalidMaterialRequestLineException("Serial-tracked transfers require serialUnitId and quantity 1");
            }
            InventorySerialUnitEntity unit = serialUnitRepository
                    .findForUpdate(tenantId, line.serialUnitId())
                    .orElseThrow(() -> new InventorySerialUnitNotFoundException(line.serialUnitId()));
            if (!unit.getInventoryItemId().equals(line.inventoryItemId())
                    || !InventorySerialUnitEntity.STATUS_IN_STOCK.equals(unit.getStatus())
                    || !fromCustody.getId().equals(unit.getStockLocationId())) {
                throw new InvalidMaterialRequestLineException("Serial unit is not available in your custody");
            }
            stockMovementService.reserveCustody(
                    line.inventoryItemId(), fromCustody.getId(), fromCustody.getHolderUserId(), BigDecimal.ONE);
            unit.setStatus(InventorySerialUnitEntity.STATUS_RESERVED);
            serialUnitRepository.save(unit);
        } else {
            if (line.serialUnitId() != null) {
                throw new InvalidMaterialRequestLineException("Quantity item lines cannot include serialUnitId");
            }
            if (line.quantity() == null || line.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new InvalidMaterialRequestLineException("Transfer quantity must be positive");
            }
            stockMovementService.reserveCustody(
                    line.inventoryItemId(), fromCustody.getId(), fromCustody.getHolderUserId(), line.quantity());
        }
    }

    private void moveAcceptedLine(
            UUID tenantId,
            StockLocationEntity fromCustody,
            StockLocationEntity toCustody,
            MaterialCustodyTransferEntity transfer,
            MaterialCustodyTransferLineEntity line,
            String reference) {
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, line.getInventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(line.getInventoryItemId()));
        if (item.isTracksSerial()) {
            UUID serialUnitId = Objects.requireNonNull(line.getSerialUnitId());
            stockMovementService.fulfillSerialCustodyReservationTransfer(
                    line.getInventoryItemId(),
                    fromCustody.getId(),
                    toCustody.getId(),
                    transfer.getToUserId(),
                    reference,
                    "Custody transfer accepted");
            InventorySerialUnitEntity unit = serialUnitRepository
                    .findForUpdate(tenantId, serialUnitId)
                    .orElseThrow(() -> new InventorySerialUnitNotFoundException(serialUnitId));
            unit.setStatus(InventorySerialUnitEntity.STATUS_IN_STOCK);
            unit.setStockLocationId(toCustody.getId());
            serialUnitRepository.save(unit);
            allocateSerialTransfer(tenantId, transfer.getFromUserId(), transfer.getToUserId(), serialUnitId);
        } else {
            stockMovementService.fulfillCustodyReservationTransfer(
                    line.getInventoryItemId(),
                    fromCustody.getId(),
                    toCustody.getId(),
                    line.getQuantity(),
                    transfer.getToUserId(),
                    reference,
                    "Custody transfer accepted");
            allocateQuantityTransfer(
                    tenantId, transfer.getFromUserId(), transfer.getToUserId(), line.getInventoryItemId(), line.getQuantity());
        }
    }

    private void allocateQuantityTransfer(
            UUID tenantId, UUID fromUserId, UUID toUserId, UUID inventoryItemId, BigDecimal quantity) {
        BigDecimal remaining = quantity;
        for (MaterialRequestLineEntity holding :
                materialRequestLineRepository.findOpenHoldingLines(tenantId, fromUserId, inventoryItemId)) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal available = holding.quantityAvailableToUse();
            if (available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal applied = available.min(remaining);
            holding.setTransferredQuantity(holding.getTransferredQuantity().add(applied));
            if (holding.quantityAvailableToUse().compareTo(BigDecimal.ZERO) == 0) {
                holding.setCurrentHolderUserId(toUserId);
            }
            materialRequestLineRepository.save(holding);
            remaining = remaining.subtract(applied);
        }
    }

    private void allocateSerialTransfer(UUID tenantId, UUID fromUserId, UUID toUserId, UUID serialUnitId) {
        for (MaterialRequestLineEntity holding :
                materialRequestLineRepository.findOpenSerialHoldingLines(tenantId, fromUserId, serialUnitId)) {
            holding.setTransferredQuantity(holding.getTransferredQuantity().add(BigDecimal.ONE));
            holding.setCurrentHolderUserId(toUserId);
            materialRequestLineRepository.save(holding);
        }
    }

    private void releaseReservations(UUID tenantId, MaterialCustodyTransferEntity transfer) {
        StockLocationEntity fromCustody = requireCustody(tenantId, transfer.getFromUserId());
        List<MaterialCustodyTransferLineEntity> lines =
                lineRepository.findByTenantIdAndTransferIdOrderByIdAsc(tenantId, transfer.getId());
        for (MaterialCustodyTransferLineEntity line : lines) {
            stockMovementService.releaseReservation(
                    line.getInventoryItemId(), fromCustody.getId(), line.getQuantity());
            if (line.getSerialUnitId() != null) {
                InventorySerialUnitEntity unit = serialUnitRepository
                        .findForUpdate(tenantId, line.getSerialUnitId())
                        .orElseThrow(() -> new InventorySerialUnitNotFoundException(line.getSerialUnitId()));
                if (InventorySerialUnitEntity.STATUS_RESERVED.equals(unit.getStatus())) {
                    unit.setStatus(InventorySerialUnitEntity.STATUS_IN_STOCK);
                    serialUnitRepository.save(unit);
                }
            }
        }
    }

    private MaterialCustodyTransferEntity requirePending(UUID tenantId, UUID transferId) {
        MaterialCustodyTransferEntity transfer = transferRepository
                .findForUpdate(tenantId, transferId)
                .orElseThrow(() -> new MaterialCustodyTransferNotFoundException(transferId));
        if (!MaterialCustodyTransferEntity.STATUS_PENDING.equals(transfer.getStatus())) {
            throw new InvalidMaterialRequestStateException("Only pending transfers can be decided");
        }
        return transfer;
    }

    private StockLocationEntity requireCustody(UUID tenantId, UUID holderUserId) {
        return stockLocationRepository
                .findByTenantIdAndLocationTypeAndHolderUserId(tenantId, StockLocationEntity.TYPE_CUSTODY, holderUserId)
                .orElseThrow(() -> new InvalidMaterialRequestStateException("Holder has no custody location"));
    }

    private void assertCanView(UUID userId, UUID tenantId, MaterialCustodyTransferEntity transfer) {
        if (userId.equals(transfer.getFromUserId()) || userId.equals(transfer.getToUserId())) {
            return;
        }
        switch (materialGovernanceAccess.visibilityScope(userId, tenantId)) {
            case TENANT -> {}
            case PARTICIPANT -> throw new MaterialCustodyTransferNotFoundException(transfer.getId());
            case ORGANIZATION -> {
                List<UUID> units = materialGovernanceAccess.readableOrganizationUnits(userId, tenantId);
                if (!units.contains(transfer.getOrganizationUnitId())) {
                    throw new MaterialCustodyTransferNotFoundException(transfer.getId());
                }
            }
        }
    }

    private void recordEvent(
            UUID tenantId, String eventType, UUID actorUserId, UUID locationId, Map<String, Object> details) {
        MaterialEventEntity event = new MaterialEventEntity();
        event.setTenantId(tenantId);
        event.setEventType(eventType);
        event.setActorUserId(actorUserId);
        event.setStockLocationId(locationId);
        event.setDetails(details);
        materialEventRepository.save(event);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
