package com.aquasense.inventory.application;

import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.inventory.api.MaterialRequestWorkOrderApi;
import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitEntity;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import com.aquasense.inventory.infrastructure.MaterialEventEntity;
import com.aquasense.inventory.infrastructure.MaterialEventRepository;
import com.aquasense.inventory.infrastructure.MaterialRequestEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestLineEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestLineRepository;
import com.aquasense.inventory.infrastructure.MaterialRequestRepository;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MaterialRequestManagementService {

    private final MaterialRequestRepository materialRequestRepository;
    private final MaterialRequestLineRepository materialRequestLineRepository;
    private final MaterialEventRepository materialEventRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventorySerialUnitRepository serialUnitRepository;
    private final StockLocationManagementService stockLocationManagementService;
    private final StockMovementService stockMovementService;
    private final CustodyStockLocationService custodyStockLocationService;
    private final StockLocationRepository stockLocationRepository;
    private final TenantMembershipApi tenantMembershipApi;
    private final InventoryAccessContext inventoryAccessContext;
    private final MaterialGovernanceAccess materialGovernanceAccess;
    private final MaterialRequestWorkOrderApi materialRequestWorkOrderApi;

    public MaterialRequestManagementService(
            MaterialRequestRepository materialRequestRepository,
            MaterialRequestLineRepository materialRequestLineRepository,
            MaterialEventRepository materialEventRepository,
            InventoryItemRepository inventoryItemRepository,
            InventorySerialUnitRepository serialUnitRepository,
            StockLocationManagementService stockLocationManagementService,
            StockMovementService stockMovementService,
            CustodyStockLocationService custodyStockLocationService,
            StockLocationRepository stockLocationRepository,
            TenantMembershipApi tenantMembershipApi,
            InventoryAccessContext inventoryAccessContext,
            MaterialGovernanceAccess materialGovernanceAccess,
            MaterialRequestWorkOrderApi materialRequestWorkOrderApi) {
        this.materialRequestRepository = materialRequestRepository;
        this.materialRequestLineRepository = materialRequestLineRepository;
        this.materialEventRepository = materialEventRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.serialUnitRepository = serialUnitRepository;
        this.stockLocationManagementService = stockLocationManagementService;
        this.stockMovementService = stockMovementService;
        this.custodyStockLocationService = custodyStockLocationService;
        this.stockLocationRepository = stockLocationRepository;
        this.tenantMembershipApi = tenantMembershipApi;
        this.inventoryAccessContext = inventoryAccessContext;
        this.materialGovernanceAccess = materialGovernanceAccess;
        this.materialRequestWorkOrderApi = materialRequestWorkOrderApi;
    }

    public record SubmitLine(UUID inventoryItemId, UUID serialUnitId, BigDecimal requestedQuantity) {}

    public record ApproveLine(UUID lineId, BigDecimal approvedQuantity) {}

    public record HandoverLine(UUID lineId, BigDecimal handedQuantity) {}

    public record ReceiveLine(UUID lineId, BigDecimal receivedQuantity) {}

    public record ReturnLine(UUID lineId, BigDecimal returnedQuantity) {}

    public record MaterialRequestView(MaterialRequestEntity request, List<MaterialRequestLineEntity> lines) {}

    public record MaterialRequestSummaryLabels(String workOrderNumber, String itemSummary) {}

    @Transactional(readOnly = true)
    public List<MaterialRequestWorkOrderApi.OpenAssignedWorkOrder> listOpenAssignedWorkOrders(
            UUID organizationUnitId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        return materialRequestWorkOrderApi.listOpenAssignedTo(tenantId, userId, organizationUnitId);
    }

    @Transactional(readOnly = true)
    public Page<MaterialRequestEntity> list(String status, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        return switch (materialGovernanceAccess.visibilityScope(userId, tenantId)) {
            case TENANT -> materialRequestRepository.search(tenantId, status, pageable);
            case PARTICIPANT -> materialRequestRepository.searchForParticipant(tenantId, userId, status, pageable);
            case ORGANIZATION -> {
                List<UUID> units = materialGovernanceAccess.readableOrganizationUnits(userId, tenantId);
                if (units.isEmpty()) {
                    yield materialRequestRepository.searchForParticipant(tenantId, userId, status, pageable);
                }
                yield materialRequestRepository.searchForOrganizationApprover(
                        tenantId, userId, units, status, pageable);
            }
        };
    }

    @Transactional(readOnly = true)
    public Map<UUID, MaterialRequestSummaryLabels> labelsFor(List<MaterialRequestEntity> requests) {
        if (requests == null || requests.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.requireTenantId();
        List<UUID> requestIds = requests.stream().map(MaterialRequestEntity::getId).toList();
        List<MaterialRequestLineEntity> lines =
                materialRequestLineRepository.findByTenantIdAndMaterialRequestIdInOrderByIdAsc(tenantId, requestIds);
        Set<UUID> itemIds = lines.stream().map(MaterialRequestLineEntity::getInventoryItemId).collect(Collectors.toSet());
        Map<UUID, InventoryItemEntity> items = itemIds.isEmpty()
                ? Map.of()
                : inventoryItemRepository.findByTenantIdAndIdIn(tenantId, itemIds).stream()
                        .collect(Collectors.toMap(InventoryItemEntity::getId, item -> item, (a, b) -> a));
        Map<UUID, List<MaterialRequestLineEntity>> linesByRequest = new LinkedHashMap<>();
        for (MaterialRequestLineEntity line : lines) {
            linesByRequest.computeIfAbsent(line.getMaterialRequestId(), ignored -> new ArrayList<>()).add(line);
        }
        Set<UUID> workOrderIds = requests.stream()
                .map(MaterialRequestEntity::getWorkOrderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> workOrderNumbers = materialRequestWorkOrderApi.workOrderNumbers(tenantId, workOrderIds);
        Map<UUID, MaterialRequestSummaryLabels> labels = new HashMap<>();
        for (MaterialRequestEntity request : requests) {
            String itemSummary = linesByRequest.getOrDefault(request.getId(), List.of()).stream()
                    .map(line -> {
                        InventoryItemEntity item = items.get(line.getInventoryItemId());
                        String name = item == null
                                ? line.getInventoryItemId().toString()
                                : item.getItemCode() + " · " + item.getName();
                        return name + " × " + line.getRequestedQuantity().stripTrailingZeros().toPlainString();
                    })
                    .collect(Collectors.joining("; "));
            String workOrderNumber = request.getWorkOrderId() == null
                    ? null
                    : workOrderNumbers.get(request.getWorkOrderId());
            labels.put(
                    request.getId(),
                    new MaterialRequestSummaryLabels(
                            workOrderNumber, itemSummary.isBlank() ? null : itemSummary));
        }
        return labels;
    }

    @Transactional(readOnly = true)
    public MaterialRequestView getView(UUID requestId) {
        MaterialRequestEntity request = get(requestId);
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        materialGovernanceAccess.assertCanView(userId, tenantId, request);
        List<MaterialRequestLineEntity> lines = materialRequestLineRepository.findByTenantIdAndMaterialRequestIdOrderByIdAsc(
                request.getTenantId(), requestId);
        return new MaterialRequestView(request, lines);
    }

    @Transactional(readOnly = true)
    public Page<MaterialEventEntity> listEvents(UUID requestId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        MaterialRequestEntity request = materialRequestRepository
                .findByTenantIdAndId(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        UUID userId = inventoryAccessContext.requireUserId(tenantId);
        materialGovernanceAccess.assertCanView(userId, tenantId, request);
        return materialEventRepository.findByTenantIdAndMaterialRequestIdOrderByCreatedAtDesc(
                tenantId, requestId, pageable);
    }

    @Transactional
    public MaterialRequestView submit(
            UUID recipientUserId,
            UUID sourceStockLocationId,
            UUID organizationUnitId,
            String purpose,
            UUID workOrderId,
            String idempotencyKey,
            List<SubmitLine> lines) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID requesterUserId = inventoryAccessContext.requireUserId(tenantId);
        materialGovernanceAccess.assertCanSubmit(requesterUserId, recipientUserId, tenantId);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = materialRequestRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
            if (existing.isPresent()) {
                return getView(existing.get().getId());
            }
        }
        validateSubmit(
                tenantId,
                recipientUserId,
                sourceStockLocationId,
                organizationUnitId,
                purpose,
                workOrderId,
                lines);

        MaterialRequestEntity request = new MaterialRequestEntity();
        request.setTenantId(tenantId);
        request.setRequesterUserId(requesterUserId);
        request.setRecipientUserId(recipientUserId);
        request.setSourceStockLocationId(sourceStockLocationId);
        request.setOrganizationUnitId(organizationUnitId);
        request.setPurpose(purpose);
        request.setWorkOrderId(workOrderId);
        request.setStatus(MaterialRequestEntity.STATUS_SUBMITTED);
        request.setIdempotencyKey(blankToNull(idempotencyKey));
        request = materialRequestRepository.save(request);

        for (SubmitLine line : lines) {
            MaterialRequestLineEntity entity = new MaterialRequestLineEntity();
            entity.setTenantId(tenantId);
            entity.setMaterialRequestId(request.getId());
            entity.setInventoryItemId(line.inventoryItemId());
            entity.setSerialUnitId(line.serialUnitId());
            entity.setRequestedQuantity(line.requestedQuantity());
            materialRequestLineRepository.save(entity);
        }

        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_REQUEST_SUBMITTED,
                requesterUserId,
                request.getId(),
                null,
                null,
                sourceStockLocationId,
                null,
                Map.of("purpose", purpose));

        return getView(request.getId());
    }

    @Transactional
    public MaterialRequestView approve(UUID requestId, List<ApproveLine> lineApprovals) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID deciderUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialRequestEntity request = materialRequestRepository
                .findForUpdate(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        if (!MaterialRequestEntity.STATUS_SUBMITTED.equals(request.getStatus())) {
            throw new InvalidMaterialRequestStateException("Only submitted requests can be approved");
        }
        materialGovernanceAccess.assertApproverSeparation(deciderUserId, request);

        List<MaterialRequestLineEntity> lines = materialRequestLineRepository.findByTenantIdAndMaterialRequestIdOrderByIdAsc(
                tenantId, requestId);
        Map<UUID, BigDecimal> approvalByLine = resolveApprovals(lines, lineApprovals);

        custodyStockLocationService.ensureCustodyLocation(
                request.getOrganizationUnitId(), request.getRecipientUserId());

        UUID sourceLocationId = request.getSourceStockLocationId();
        for (MaterialRequestLineEntity line : lines) {
            BigDecimal approvedQty = approvalByLine.get(line.getId());
            line.setApprovedQuantity(approvedQty);
            if (approvedQty.compareTo(BigDecimal.ZERO) > 0) {
                reserveLine(tenantId, sourceLocationId, line, approvedQty);
            }
        }
        materialRequestLineRepository.saveAll(lines);

        request.setStatus(MaterialRequestEntity.STATUS_APPROVED);
        request.setDecidedAt(Instant.now());
        request.setDecidedByUserId(deciderUserId);
        materialRequestRepository.save(request);

        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_REQUEST_APPROVED,
                deciderUserId,
                requestId,
                null,
                null,
                sourceLocationId,
                null,
                Map.of("recipientUserId", request.getRecipientUserId().toString()));

        return getView(requestId);
    }

    @Transactional
    public MaterialRequestView reject(UUID requestId, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID deciderUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialRequestEntity request = materialRequestRepository
                .findForUpdate(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        if (!MaterialRequestEntity.STATUS_SUBMITTED.equals(request.getStatus())) {
            throw new InvalidMaterialRequestStateException("Only submitted requests can be rejected");
        }
        materialGovernanceAccess.assertApproverSeparation(deciderUserId, request);

        request.setStatus(MaterialRequestEntity.STATUS_REJECTED);
        request.setRejectionReason(reason);
        request.setDecidedAt(Instant.now());
        request.setDecidedByUserId(deciderUserId);
        materialRequestRepository.save(request);

        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_REQUEST_REJECTED,
                deciderUserId,
                requestId,
                null,
                null,
                request.getSourceStockLocationId(),
                null,
                Map.of("reason", reason == null ? "" : reason));

        return getView(requestId);
    }

    @Transactional
    public MaterialRequestView cancel(UUID requestId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID actorUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialRequestEntity request = materialRequestRepository
                .findForUpdate(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        if (MaterialRequestEntity.STATUS_SUBMITTED.equals(request.getStatus())) {
            if (!request.getRequesterUserId().equals(actorUserId)) {
                throw new InvalidMaterialRequestStateException("Only the requester can cancel a submitted request");
            }
        } else if (MaterialRequestEntity.STATUS_APPROVED.equals(request.getStatus())) {
            if (!request.getRequesterUserId().equals(actorUserId)) {
                throw new InvalidMaterialRequestStateException("Only the requester can cancel an approved request");
            }
            List<MaterialRequestLineEntity> lines = materialRequestLineRepository.findByTenantIdAndMaterialRequestIdOrderByIdAsc(
                    tenantId, requestId);
            if (lines.stream().anyMatch(line -> line.getHandedOverQuantity().compareTo(BigDecimal.ZERO) > 0)) {
                throw new InvalidMaterialRequestStateException("Cannot cancel after handover has started");
            }
            releaseOutstandingReservations(tenantId, request, lines);
        } else {
            throw new InvalidMaterialRequestStateException("Request cannot be cancelled in its current status");
        }

        request.setStatus(MaterialRequestEntity.STATUS_CANCELLED);
        request.setDecidedAt(Instant.now());
        request.setDecidedByUserId(actorUserId);
        materialRequestRepository.save(request);

        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_REQUEST_CANCELLED,
                actorUserId,
                requestId,
                null,
                null,
                request.getSourceStockLocationId(),
                null,
                Map.of());

        return getView(requestId);
    }

    @Transactional
    public MaterialRequestView handOver(UUID requestId, List<HandoverLine> handovers) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storekeeperUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialRequestEntity request = materialRequestRepository
                .findForUpdate(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        assertHandoverAllowed(request);
        if (request.getRecipientUserId().equals(storekeeperUserId)) {
            throw new MaterialRequestSeparationOfDutiesException("Storekeeper cannot hand material to themselves as recipient");
        }
        if (handovers == null || handovers.isEmpty()) {
            throw new InvalidMaterialRequestLineException("At least one handover line is required");
        }
        List<MaterialRequestLineEntity> lines = materialRequestLineRepository.findByTenantIdAndMaterialRequestIdOrderByIdAsc(
                tenantId, requestId);
        Map<UUID, MaterialRequestLineEntity> lineById = mapLinesById(lines);
        for (HandoverLine handover : handovers) {
            MaterialRequestLineEntity line = lineById.get(handover.lineId());
            if (line == null) {
                throw new InvalidMaterialRequestLineException("Unknown material request line: " + handover.lineId());
            }
            applyHandover(tenantId, request, line, handover.handedQuantity());
        }
        materialRequestLineRepository.saveAll(lines);
        request.setStatus(computeFulfillmentStatus(lines));
        materialRequestRepository.save(request);
        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_REQUEST_HANDED_OVER,
                storekeeperUserId,
                requestId,
                null,
                null,
                request.getSourceStockLocationId(),
                null,
                Map.of());
        return getView(requestId);
    }

    @Transactional
    public MaterialRequestView receive(UUID requestId, List<ReceiveLine> receipts) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID actorUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialRequestEntity request = materialRequestRepository
                .findForUpdate(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        assertReceiveAllowed(request);
        if (!request.getRecipientUserId().equals(actorUserId)) {
            throw new MaterialRequestSeparationOfDutiesException("Only the designated recipient can confirm receipt");
        }
        if (receipts == null || receipts.isEmpty()) {
            throw new InvalidMaterialRequestLineException("At least one receive line is required");
        }
        StockLocationEntity custodyLocation = custodyStockLocationService.ensureCustodyLocation(
                request.getOrganizationUnitId(), request.getRecipientUserId());
        List<MaterialRequestLineEntity> lines = materialRequestLineRepository.findByTenantIdAndMaterialRequestIdOrderByIdAsc(
                tenantId, requestId);
        Map<UUID, MaterialRequestLineEntity> lineById = mapLinesById(lines);
        String reference = "MR-" + requestId;
        for (ReceiveLine receipt : receipts) {
            MaterialRequestLineEntity line = lineById.get(receipt.lineId());
            if (line == null) {
                throw new InvalidMaterialRequestLineException("Unknown material request line: " + receipt.lineId());
            }
            applyReceive(tenantId, request, custodyLocation, line, receipt.receivedQuantity(), reference);
        }
        materialRequestLineRepository.saveAll(lines);
        request.setStatus(computeFulfillmentStatus(lines));
        materialRequestRepository.save(request);
        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_REQUEST_RECEIVED,
                actorUserId,
                requestId,
                null,
                null,
                custodyLocation.getId(),
                null,
                Map.of());
        return getView(requestId);
    }

    @Transactional
    public MaterialRequestView returnToStore(UUID requestId, List<ReturnLine> returns) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID storekeeperUserId = inventoryAccessContext.requireUserId(tenantId);
        MaterialRequestEntity request = materialRequestRepository
                .findForUpdate(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        assertReturnAllowed(request);
        if (returns == null || returns.isEmpty()) {
            throw new InvalidMaterialRequestLineException("At least one return line is required");
        }
        StockLocationEntity custodyLocation = stockLocationRepository
                .findByTenantIdAndLocationTypeAndHolderUserId(
                        tenantId, StockLocationEntity.TYPE_CUSTODY, request.getRecipientUserId())
                .orElseThrow(() -> new InvalidMaterialRequestStateException("Recipient has no custody location"));
        List<MaterialRequestLineEntity> lines = materialRequestLineRepository.findByTenantIdAndMaterialRequestIdOrderByIdAsc(
                tenantId, requestId);
        Map<UUID, MaterialRequestLineEntity> lineById = mapLinesById(lines);
        String reference = "MR-RET-" + requestId;
        for (ReturnLine returnLine : returns) {
            MaterialRequestLineEntity line = lineById.get(returnLine.lineId());
            if (line == null) {
                throw new InvalidMaterialRequestLineException("Unknown material request line: " + returnLine.lineId());
            }
            applyReturn(tenantId, request, custodyLocation, line, returnLine.returnedQuantity(), reference);
        }
        materialRequestLineRepository.saveAll(lines);
        recordEvent(
                tenantId,
                MaterialEventEntity.TYPE_REQUEST_RETURNED,
                storekeeperUserId,
                requestId,
                null,
                null,
                request.getSourceStockLocationId(),
                null,
                Map.of());
        return getView(requestId);
    }

    private void reserveLine(UUID tenantId, UUID sourceLocationId, MaterialRequestLineEntity line, BigDecimal qty) {
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, line.getInventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(line.getInventoryItemId()));
        if (item.isTracksSerial()) {
            UUID serialUnitId = Objects.requireNonNull(line.getSerialUnitId(), "serial_unit_id required");
            InventorySerialUnitEntity unit = serialUnitRepository
                    .findForUpdate(tenantId, serialUnitId)
                    .orElseThrow(() -> new InventorySerialUnitNotFoundException(serialUnitId));
            if (!InventorySerialUnitEntity.STATUS_IN_STOCK.equals(unit.getStatus())
                    || !sourceLocationId.equals(unit.getStockLocationId())) {
                throw new InvalidMaterialRequestLineException("Serial unit is not available at source location");
            }
            if (!unit.getInventoryItemId().equals(line.getInventoryItemId())) {
                throw new InvalidMaterialRequestLineException("Serial unit does not match inventory item");
            }
            stockMovementService.reserveAtLocation(line.getInventoryItemId(), sourceLocationId, BigDecimal.ONE);
            unit.setStatus(InventorySerialUnitEntity.STATUS_RESERVED);
            serialUnitRepository.save(unit);
        } else {
            stockMovementService.reserveAtLocation(line.getInventoryItemId(), sourceLocationId, qty);
        }
    }

    @Transactional
    public void releaseApprovedReservations(UUID requestId) {
        UUID tenantId = TenantContext.requireTenantId();
        MaterialRequestEntity request = materialRequestRepository
                .findByTenantIdAndId(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
        List<MaterialRequestLineEntity> lines = materialRequestLineRepository.findByTenantIdAndMaterialRequestIdOrderByIdAsc(
                tenantId, requestId);
        releaseOutstandingReservations(tenantId, request, lines);
    }

    private void releaseOutstandingReservations(
            UUID tenantId, MaterialRequestEntity request, List<MaterialRequestLineEntity> lines) {
        UUID sourceLocationId = request.getSourceStockLocationId();
        for (MaterialRequestLineEntity line : lines) {
            BigDecimal approved = line.getApprovedQuantity();
            if (approved == null || approved.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal received = line.getReceivedQuantity();
            BigDecimal toRelease = approved.subtract(received);
            if (toRelease.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            InventoryItemEntity item = inventoryItemRepository
                    .findByTenantIdAndId(tenantId, line.getInventoryItemId())
                    .orElseThrow(() -> new InventoryItemNotFoundException(line.getInventoryItemId()));
            stockMovementService.releaseReservation(line.getInventoryItemId(), sourceLocationId, toRelease);
            if (item.isTracksSerial() && line.getSerialUnitId() != null && received.compareTo(BigDecimal.ZERO) == 0) {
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

    private void applyHandover(
            UUID tenantId, MaterialRequestEntity request, MaterialRequestLineEntity line, BigDecimal handedQuantity) {
        if (handedQuantity == null || handedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidMaterialRequestLineException("Handed quantity must be positive");
        }
        BigDecimal approved = line.getApprovedQuantity();
        if (approved == null || approved.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidMaterialRequestLineException("Line was not approved for handover");
        }
        BigDecimal remaining = approved.subtract(line.getHandedOverQuantity());
        if (handedQuantity.compareTo(remaining) > 0) {
            throw new InvalidMaterialRequestLineException("Handed quantity exceeds remaining approved quantity");
        }
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, line.getInventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(line.getInventoryItemId()));
        if (item.isTracksSerial()) {
            if (handedQuantity.compareTo(BigDecimal.ONE) != 0) {
                throw new InvalidMaterialRequestLineException("Serial lines must be handed one unit at a time");
            }
            UUID serialUnitId = Objects.requireNonNull(line.getSerialUnitId());
            InventorySerialUnitEntity unit = serialUnitRepository
                    .findForUpdate(tenantId, serialUnitId)
                    .orElseThrow(() -> new InventorySerialUnitNotFoundException(serialUnitId));
            if (!InventorySerialUnitEntity.STATUS_RESERVED.equals(unit.getStatus())
                    || !request.getSourceStockLocationId().equals(unit.getStockLocationId())) {
                throw new InvalidMaterialRequestLineException("Serial unit is not reserved at the source store");
            }
        }
        line.setHandedOverQuantity(line.getHandedOverQuantity().add(handedQuantity));
    }

    private void applyReceive(
            UUID tenantId,
            MaterialRequestEntity request,
            StockLocationEntity custodyLocation,
            MaterialRequestLineEntity line,
            BigDecimal receivedQuantity,
            String reference) {
        if (receivedQuantity == null || receivedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidMaterialRequestLineException("Received quantity must be positive");
        }
        BigDecimal pending = line.getHandedOverQuantity().subtract(line.getReceivedQuantity());
        if (receivedQuantity.compareTo(pending) > 0) {
            throw new InvalidMaterialRequestLineException("Received quantity exceeds handed quantity not yet confirmed");
        }
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, line.getInventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(line.getInventoryItemId()));
        UUID warehouseId = request.getSourceStockLocationId();
        if (item.isTracksSerial()) {
            if (receivedQuantity.compareTo(BigDecimal.ONE) != 0) {
                throw new InvalidMaterialRequestLineException("Serial lines must be received one unit at a time");
            }
            UUID serialUnitId = Objects.requireNonNull(line.getSerialUnitId());
            stockMovementService.fulfillSerialMaterialReservationTransfer(
                    line.getInventoryItemId(),
                    warehouseId,
                    custodyLocation.getId(),
                    request.getId(),
                    request.getRecipientUserId(),
                    reference,
                    "Material request receipt");
            InventorySerialUnitEntity unit = serialUnitRepository
                    .findForUpdate(tenantId, serialUnitId)
                    .orElseThrow(() -> new InventorySerialUnitNotFoundException(serialUnitId));
            unit.setStatus(InventorySerialUnitEntity.STATUS_IN_STOCK);
            unit.setStockLocationId(custodyLocation.getId());
            serialUnitRepository.save(unit);
        } else {
            stockMovementService.fulfillMaterialReservationTransfer(
                    line.getInventoryItemId(),
                    warehouseId,
                    custodyLocation.getId(),
                    receivedQuantity,
                    request.getId(),
                    request.getRecipientUserId(),
                    reference,
                    "Material request receipt");
        }
        line.setReceivedQuantity(line.getReceivedQuantity().add(receivedQuantity));
        line.setCurrentHolderUserId(request.getRecipientUserId());
    }

    private void applyReturn(
            UUID tenantId,
            MaterialRequestEntity request,
            StockLocationEntity custodyLocation,
            MaterialRequestLineEntity line,
            BigDecimal returnedQuantity,
            String reference) {
        if (returnedQuantity == null || returnedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidMaterialRequestLineException("Returned quantity must be positive");
        }
        if (line.getCurrentHolderUserId() != null
                && !line.getCurrentHolderUserId().equals(request.getRecipientUserId())) {
            throw new InvalidMaterialRequestLineException(
                    "This material was transferred; the current holder must return it from their holdings");
        }
        BigDecimal inCustody = line.quantityAvailableToUse();
        if (returnedQuantity.compareTo(inCustody) > 0) {
            throw new InvalidMaterialRequestLineException("Returned quantity exceeds quantity held from this request");
        }
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, line.getInventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(line.getInventoryItemId()));
        UUID warehouseId = request.getSourceStockLocationId();
        if (item.isTracksSerial()) {
            if (returnedQuantity.compareTo(BigDecimal.ONE) != 0) {
                throw new InvalidMaterialRequestLineException("Serial lines must be returned one unit at a time");
            }
            UUID serialUnitId = Objects.requireNonNull(line.getSerialUnitId());
            stockMovementService.returnSerialMaterialFromCustody(
                    line.getInventoryItemId(),
                    custodyLocation.getId(),
                    warehouseId,
                    request.getId(),
                    request.getRecipientUserId(),
                    reference,
                    "Material request return");
            InventorySerialUnitEntity unit = serialUnitRepository
                    .findForUpdate(tenantId, serialUnitId)
                    .orElseThrow(() -> new InventorySerialUnitNotFoundException(serialUnitId));
            if (!InventorySerialUnitEntity.STATUS_IN_STOCK.equals(unit.getStatus())
                    || !custodyLocation.getId().equals(unit.getStockLocationId())) {
                throw new InvalidMaterialRequestLineException("Serial unit is not available in custody to return");
            }
            unit.setStockLocationId(warehouseId);
            unit.setStatus(InventorySerialUnitEntity.STATUS_IN_STOCK);
            serialUnitRepository.save(unit);
        } else {
            stockMovementService.returnMaterialFromCustody(
                    line.getInventoryItemId(),
                    custodyLocation.getId(),
                    warehouseId,
                    returnedQuantity,
                    request.getId(),
                    request.getRecipientUserId(),
                    reference,
                    "Material request return");
        }
        line.setReturnedQuantity(line.getReturnedQuantity().add(returnedQuantity));
    }

    private static Map<UUID, MaterialRequestLineEntity> mapLinesById(List<MaterialRequestLineEntity> lines) {
        Map<UUID, MaterialRequestLineEntity> map = new HashMap<>();
        for (MaterialRequestLineEntity line : lines) {
            map.put(line.getId(), line);
        }
        return map;
    }

    private static void assertHandoverAllowed(MaterialRequestEntity request) {
        if (!MaterialRequestEntity.STATUS_APPROVED.equals(request.getStatus())
                && !MaterialRequestEntity.STATUS_HANDED_OVER.equals(request.getStatus())
                && !MaterialRequestEntity.STATUS_PARTIALLY_RECEIVED.equals(request.getStatus())) {
            throw new InvalidMaterialRequestStateException("Request is not ready for handover");
        }
    }

    private static void assertReceiveAllowed(MaterialRequestEntity request) {
        if (!MaterialRequestEntity.STATUS_HANDED_OVER.equals(request.getStatus())
                && !MaterialRequestEntity.STATUS_PARTIALLY_RECEIVED.equals(request.getStatus())) {
            throw new InvalidMaterialRequestStateException("Request is not ready for receipt");
        }
    }

    private static void assertReturnAllowed(MaterialRequestEntity request) {
        if (!MaterialRequestEntity.STATUS_PARTIALLY_RECEIVED.equals(request.getStatus())
                && !MaterialRequestEntity.STATUS_RECEIVED.equals(request.getStatus())) {
            throw new InvalidMaterialRequestStateException("Request is not eligible for return");
        }
    }

    private static String computeFulfillmentStatus(List<MaterialRequestLineEntity> lines) {
        boolean anyHanded = false;
        boolean anyReceived = false;
        boolean allFulfillmentComplete = true;
        for (MaterialRequestLineEntity line : lines) {
            BigDecimal approved = line.getApprovedQuantity();
            if (approved == null || approved.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (line.getHandedOverQuantity().compareTo(BigDecimal.ZERO) > 0) {
                anyHanded = true;
            }
            if (line.getReceivedQuantity().compareTo(BigDecimal.ZERO) > 0) {
                anyReceived = true;
            }
            boolean lineComplete = line.getHandedOverQuantity().compareTo(approved) >= 0
                    && line.getReceivedQuantity().compareTo(line.getHandedOverQuantity()) >= 0;
            if (!lineComplete) {
                allFulfillmentComplete = false;
            }
        }
        if (allFulfillmentComplete && anyReceived) {
            return MaterialRequestEntity.STATUS_RECEIVED;
        }
        if (anyReceived) {
            return MaterialRequestEntity.STATUS_PARTIALLY_RECEIVED;
        }
        if (anyHanded) {
            return MaterialRequestEntity.STATUS_HANDED_OVER;
        }
        return MaterialRequestEntity.STATUS_APPROVED;
    }

    private Map<UUID, BigDecimal> resolveApprovals(
            List<MaterialRequestLineEntity> lines, List<ApproveLine> lineApprovals) {
        Map<UUID, BigDecimal> result = new HashMap<>();
        if (lineApprovals == null || lineApprovals.isEmpty()) {
            for (MaterialRequestLineEntity line : lines) {
                result.put(line.getId(), line.getRequestedQuantity());
            }
            return result;
        }
        for (ApproveLine approval : lineApprovals) {
            result.put(approval.lineId(), approval.approvedQuantity());
        }
        for (MaterialRequestLineEntity line : lines) {
            BigDecimal approved = result.getOrDefault(line.getId(), BigDecimal.ZERO);
            if (approved.compareTo(BigDecimal.ZERO) < 0) {
                throw new InvalidMaterialRequestLineException("Approved quantity cannot be negative");
            }
            if (approved.compareTo(line.getRequestedQuantity()) > 0) {
                throw new InvalidMaterialRequestLineException("Approved quantity exceeds requested quantity");
            }
        }
        return result;
    }

    private void validateSubmit(
            UUID tenantId,
            UUID recipientUserId,
            UUID sourceStockLocationId,
            UUID organizationUnitId,
            String purpose,
            UUID workOrderId,
            List<SubmitLine> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new InvalidMaterialRequestLineException("At least one line is required");
        }
        if (!tenantMembershipApi.hasActiveMembership(recipientUserId, tenantId)) {
            throw new IllegalArgumentException("Recipient is not an active tenant member");
        }
        stockLocationManagementService.assertOrganizationReadable(tenantId, organizationUnitId);
        StockLocationEntity source = stockLocationManagementService.get(sourceStockLocationId);
        if (!StockLocationEntity.TYPE_WAREHOUSE.equals(source.getLocationType())) {
            throw new InvalidMaterialRequestStateException("Material must be requested from a warehouse location");
        }
        if (!source.getOrganizationUnitId().equals(organizationUnitId)) {
            throw new InvalidMaterialRequestStateException("Source location must belong to the request organization unit");
        }
        validatePurpose(purpose);
        validateWorkOrder(tenantId, recipientUserId, organizationUnitId, purpose, workOrderId);
        for (SubmitLine line : lines) {
            validateSubmitLine(tenantId, sourceStockLocationId, line);
        }
    }

    private void validateWorkOrder(
            UUID tenantId,
            UUID recipientUserId,
            UUID organizationUnitId,
            String purpose,
            UUID workOrderId) {
        if ("CUSTOMER_WORK_ORDER".equals(purpose) && workOrderId == null) {
            throw new InvalidMaterialRequestWorkOrderException(
                    "A work order is required when purpose is CUSTOMER_WORK_ORDER");
        }
        if (workOrderId == null) {
            return;
        }
        MaterialRequestWorkOrderApi.WorkOrderMaterialRef workOrder = materialRequestWorkOrderApi
                .findWorkOrder(tenantId, workOrderId)
                .orElseThrow(() -> new InvalidMaterialRequestWorkOrderException(
                        "Work order was not found in this tenant"));
        if (!organizationUnitId.equals(workOrder.organizationUnitId())) {
            throw new InvalidMaterialRequestWorkOrderException(
                    "Work order must belong to the material request organization unit");
        }
        if ("COMPLETED".equals(workOrder.status()) || "CANCELLED".equals(workOrder.status())) {
            throw new InvalidMaterialRequestWorkOrderException("Work order must be open");
        }
        if (workOrder.assignedTo() == null || !recipientUserId.equals(workOrder.assignedTo())) {
            throw new InvalidMaterialRequestWorkOrderException(
                    "Work order must be assigned to the material recipient");
        }
    }

    private void validateSubmitLine(UUID tenantId, UUID sourceStockLocationId, SubmitLine line) {
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, line.inventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(line.inventoryItemId()));
        if (!InventoryItemEntity.STATUS_ACTIVE.equals(item.getStatus())) {
            throw new InactiveInventoryResourceException("Inventory item is not active");
        }
        if (item.isTracksSerial()) {
            if (line.serialUnitId() == null
                    || line.requestedQuantity() == null
                    || line.requestedQuantity().compareTo(BigDecimal.ONE) != 0) {
                throw new InvalidMaterialRequestLineException("Serial-tracked lines require serialUnitId and quantity 1");
            }
            InventorySerialUnitEntity unit = serialUnitRepository
                    .findByTenantIdAndId(tenantId, line.serialUnitId())
                    .orElseThrow(() -> new InventorySerialUnitNotFoundException(line.serialUnitId()));
            if (!InventorySerialUnitEntity.STATUS_IN_STOCK.equals(unit.getStatus())
                    || !sourceStockLocationId.equals(unit.getStockLocationId())) {
                throw new InvalidMaterialRequestLineException("Serial unit is not in stock at source location");
            }
        } else if (line.serialUnitId() != null) {
            throw new InvalidMaterialRequestLineException("Quantity item lines cannot include serialUnitId");
        } else if (line.requestedQuantity() == null || line.requestedQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidMaterialRequestLineException("Requested quantity must be positive");
        }
    }

    private static void validatePurpose(String purpose) {
        if (purpose == null
                || !List.of(
                                "CUSTOMER_WORK_ORDER",
                                "NETWORK_PLANT",
                                "INTERNAL",
                                "STANDING_STOCK")
                        .contains(purpose)) {
            throw new IllegalArgumentException("Invalid material request purpose");
        }
    }

    private MaterialRequestEntity get(UUID requestId) {
        UUID tenantId = TenantContext.requireTenantId();
        return materialRequestRepository
                .findByTenantIdAndId(tenantId, requestId)
                .orElseThrow(() -> new MaterialRequestNotFoundException(requestId));
    }

    private void recordEvent(
            UUID tenantId,
            String eventType,
            UUID actorUserId,
            UUID materialRequestId,
            UUID inventoryItemId,
            UUID serialUnitId,
            UUID stockLocationId,
            BigDecimal quantity,
            Map<String, Object> details) {
        MaterialEventEntity event = new MaterialEventEntity();
        event.setTenantId(tenantId);
        event.setEventType(eventType);
        event.setActorUserId(actorUserId);
        event.setMaterialRequestId(materialRequestId);
        event.setInventoryItemId(inventoryItemId);
        event.setSerialUnitId(serialUnitId);
        event.setStockLocationId(stockLocationId);
        event.setQuantity(quantity);
        event.setDetails(details);
        materialEventRepository.save(event);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }
}