package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.StockBalanceEntity;
import com.aquasense.inventory.infrastructure.StockBalanceRepository;
import com.aquasense.inventory.infrastructure.StockCountLineEntity;
import com.aquasense.inventory.infrastructure.StockCountLineRepository;
import com.aquasense.inventory.infrastructure.StockCountSessionEntity;
import com.aquasense.inventory.infrastructure.StockCountSessionRepository;
import com.aquasense.inventory.infrastructure.StockMovementEntity;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class StockCountManagementService {

    private final StockCountSessionRepository sessionRepository;
    private final StockCountLineRepository lineRepository;
    private final StockLocationManagementService stockLocationManagementService;
    private final InventoryItemRepository inventoryItemRepository;
    private final StockBalanceRepository stockBalanceRepository;
    private final StockMovementService stockMovementService;
    private final InventoryAccessContext inventoryAccessContext;

    public StockCountManagementService(
            StockCountSessionRepository sessionRepository,
            StockCountLineRepository lineRepository,
            StockLocationManagementService stockLocationManagementService,
            InventoryItemRepository inventoryItemRepository,
            StockBalanceRepository stockBalanceRepository,
            StockMovementService stockMovementService,
            InventoryAccessContext inventoryAccessContext) {
        this.sessionRepository = sessionRepository;
        this.lineRepository = lineRepository;
        this.stockLocationManagementService = stockLocationManagementService;
        this.inventoryItemRepository = inventoryItemRepository;
        this.stockBalanceRepository = stockBalanceRepository;
        this.stockMovementService = stockMovementService;
        this.inventoryAccessContext = inventoryAccessContext;
    }

    @Transactional(readOnly = true)
    public Page<StockCountSessionEntity> listSessions(Pageable pageable) {
        return sessionRepository.findByTenantIdOrderByCreatedAtDesc(TenantContext.requireTenantId(), pageable);
    }

    @Transactional(readOnly = true)
    public SessionDetail getSession(UUID sessionId) {
        StockCountSessionEntity session = requireSession(sessionId);
        List<StockCountLineEntity> lines =
                lineRepository.findByTenantIdAndSessionIdOrderByCreatedAtAsc(session.getTenantId(), sessionId);
        return new SessionDetail(session, lines);
    }

    @Transactional
    public StockCountSessionEntity createSession(UUID stockLocationId) {
        UUID tenantId = TenantContext.requireTenantId();
        stockLocationManagementService.get(stockLocationId);
        stockLocationManagementService.assertManageAccess(stockLocationId);
        StockCountSessionEntity session = new StockCountSessionEntity();
        session.setTenantId(tenantId);
        session.setStockLocationId(stockLocationId);
        session.setStatus(StockCountSessionEntity.STATUS_OPEN);
        session.setCreatedBy(inventoryAccessContext.requireUserId(tenantId));
        return sessionRepository.save(session);
    }

    @Transactional
    public StockCountLineEntity upsertLine(UUID sessionId, UUID inventoryItemId, BigDecimal countedQuantity) {
        if (countedQuantity == null || countedQuantity.signum() < 0) {
            throw new IllegalArgumentException("Counted quantity must be non-negative");
        }
        StockCountSessionEntity session = requireOpenSession(sessionId);
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(session.getTenantId(), inventoryItemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(inventoryItemId));
        if (item.isTracksSerial()) {
            throw new SerializedItemQuantityMovementException(inventoryItemId);
        }
        BigDecimal systemQty = readSystemQuantity(session.getTenantId(), inventoryItemId, session.getStockLocationId());
        BigDecimal variance = countedQuantity.subtract(systemQty);
        StockCountLineEntity line = lineRepository
                .findByTenantIdAndSessionIdAndInventoryItemId(session.getTenantId(), sessionId, inventoryItemId)
                .orElseGet(() -> {
                    StockCountLineEntity entity = new StockCountLineEntity();
                    entity.setTenantId(session.getTenantId());
                    entity.setSessionId(sessionId);
                    entity.setInventoryItemId(inventoryItemId);
                    return entity;
                });
        line.setSystemQuantityOnHand(systemQty);
        line.setCountedQuantity(countedQuantity);
        line.setVarianceQuantity(variance);
        line.setLineStatus(variance.signum() == 0
                ? StockCountLineEntity.STATUS_NO_VARIANCE
                : StockCountLineEntity.STATUS_PENDING);
        line.setAdjustmentMovementId(null);
        line.setApprovedBy(null);
        line.setApprovedAt(null);
        line.setRejectionReason(null);
        return lineRepository.save(line);
    }

    @Transactional
    public StockCountSessionEntity submitSession(UUID sessionId) {
        StockCountSessionEntity session = requireOpenSession(sessionId);
        List<StockCountLineEntity> lines =
                lineRepository.findByTenantIdAndSessionIdOrderByCreatedAtAsc(session.getTenantId(), sessionId);
        if (lines.isEmpty()) {
            throw new InvalidStockCountStateException("Stock count session has no lines");
        }
        for (StockCountLineEntity line : lines) {
            if (line.getVarianceQuantity().signum() == 0) {
                line.setLineStatus(StockCountLineEntity.STATUS_NO_VARIANCE);
            } else if (StockCountLineEntity.STATUS_NO_VARIANCE.equals(line.getLineStatus())) {
                line.setLineStatus(StockCountLineEntity.STATUS_PENDING);
            }
            lineRepository.save(line);
        }
        session.setStatus(StockCountSessionEntity.STATUS_SUBMITTED);
        session.setSubmittedAt(Instant.now());
        return sessionRepository.save(session);
    }

    @Transactional
    public StockCountLineEntity approveLine(UUID sessionId, UUID lineId) {
        StockCountSessionEntity session = requireSubmittedSession(sessionId);
        UUID tenantId = session.getTenantId();
        UUID approverId = inventoryAccessContext.requireUserId(tenantId);
        if (session.getCreatedBy().equals(approverId)) {
            throw new StockCountApprovalConflictException();
        }
        StockCountLineEntity line = lineRepository
                .findByTenantIdAndSessionIdAndId(tenantId, sessionId, lineId)
                .orElseThrow(() -> new StockCountLineNotFoundException(lineId));
        if (!StockCountLineEntity.STATUS_PENDING.equals(line.getLineStatus())) {
            throw new InvalidStockCountStateException("Line is not pending approval");
        }
        BigDecimal variance = line.getVarianceQuantity();
        if (variance.signum() != 0) {
            BigDecimal abs = variance.abs();
            boolean increase = variance.signum() > 0;
            String reference = "STOCK-COUNT-" + sessionId;
            StockMovementEntity movement = stockMovementService.recordAdjustment(
                    line.getInventoryItemId(),
                    session.getStockLocationId(),
                    abs,
                    increase,
                    reference,
                    "Approved stock count variance line " + lineId);
            line.setAdjustmentMovementId(movement.getId());
        }
        line.setLineStatus(StockCountLineEntity.STATUS_APPROVED);
        line.setApprovedBy(approverId);
        line.setApprovedAt(Instant.now());
        StockCountLineEntity saved = lineRepository.save(line);
        maybeCloseSession(session);
        return saved;
    }

    @Transactional
    public StockCountLineEntity rejectLine(UUID sessionId, UUID lineId, String reason) {
        StockCountSessionEntity session = requireSubmittedSession(sessionId);
        UUID tenantId = session.getTenantId();
        UUID reviewerId = inventoryAccessContext.requireUserId(tenantId);
        if (session.getCreatedBy().equals(reviewerId)) {
            throw new StockCountApprovalConflictException();
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Rejection reason is required");
        }
        StockCountLineEntity line = lineRepository
                .findByTenantIdAndSessionIdAndId(tenantId, sessionId, lineId)
                .orElseThrow(() -> new StockCountLineNotFoundException(lineId));
        if (!StockCountLineEntity.STATUS_PENDING.equals(line.getLineStatus())) {
            throw new InvalidStockCountStateException("Line is not pending approval");
        }
        line.setLineStatus(StockCountLineEntity.STATUS_REJECTED);
        line.setApprovedBy(reviewerId);
        line.setApprovedAt(Instant.now());
        line.setRejectionReason(reason.trim());
        StockCountLineEntity saved = lineRepository.save(line);
        maybeCloseSession(session);
        return saved;
    }

    private void maybeCloseSession(StockCountSessionEntity session) {
        List<StockCountLineEntity> lines =
                lineRepository.findByTenantIdAndSessionIdOrderByCreatedAtAsc(session.getTenantId(), session.getId());
        boolean allResolved = lines.stream()
                .allMatch(line -> StockCountLineEntity.STATUS_APPROVED.equals(line.getLineStatus())
                        || StockCountLineEntity.STATUS_REJECTED.equals(line.getLineStatus())
                        || StockCountLineEntity.STATUS_NO_VARIANCE.equals(line.getLineStatus()));
        if (allResolved) {
            session.setStatus(StockCountSessionEntity.STATUS_CLOSED);
            sessionRepository.save(session);
        }
    }

    private BigDecimal readSystemQuantity(UUID tenantId, UUID itemId, UUID locationId) {
        StockBalanceEntity.StockBalanceId balanceId = new StockBalanceEntity.StockBalanceId();
        balanceId.setTenantId(tenantId);
        balanceId.setInventoryItemId(itemId);
        balanceId.setStockLocationId(locationId);
        return stockBalanceRepository
                .findById(balanceId)
                .map(StockBalanceEntity::getQuantityOnHand)
                .orElse(BigDecimal.ZERO);
    }

    private StockCountSessionEntity requireSession(UUID sessionId) {
        UUID tenantId = TenantContext.requireTenantId();
        return sessionRepository
                .findByTenantIdAndId(tenantId, sessionId)
                .orElseThrow(() -> new StockCountSessionNotFoundException(sessionId));
    }

    private StockCountSessionEntity requireOpenSession(UUID sessionId) {
        StockCountSessionEntity session = requireSession(sessionId);
        if (!StockCountSessionEntity.STATUS_OPEN.equals(session.getStatus())) {
            throw new InvalidStockCountStateException("Stock count session is not open");
        }
        return session;
    }

    private StockCountSessionEntity requireSubmittedSession(UUID sessionId) {
        StockCountSessionEntity session = requireSession(sessionId);
        if (!StockCountSessionEntity.STATUS_SUBMITTED.equals(session.getStatus())) {
            throw new InvalidStockCountStateException("Stock count session is not submitted");
        }
        return session;
    }

    public record SessionDetail(StockCountSessionEntity session, List<StockCountLineEntity> lines) {}
}