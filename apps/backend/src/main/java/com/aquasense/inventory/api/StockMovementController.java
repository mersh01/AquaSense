package com.aquasense.inventory.api;

import com.aquasense.inventory.application.StockLocationManagementService;
import com.aquasense.inventory.application.StockMovementService;
import com.aquasense.inventory.infrastructure.StockBalanceEntity;
import com.aquasense.inventory.infrastructure.StockMovementEntity;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class StockMovementController {

    private static final int MAX_PAGE_SIZE = 100;

    private final StockMovementService stockMovementService;
    private final InventoryItemLookupApi inventoryItemLookupApi;
    private final StockLocationManagementService stockLocationManagementService;

    public StockMovementController(
            StockMovementService stockMovementService,
            InventoryItemLookupApi inventoryItemLookupApi,
            StockLocationManagementService stockLocationManagementService) {
        this.stockMovementService = stockMovementService;
        this.inventoryItemLookupApi = inventoryItemLookupApi;
        this.stockLocationManagementService = stockLocationManagementService;
    }

    @GetMapping("/movements")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.movement.read\")")
    PagedStockMovementsResponse listMovements(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID inventoryItemId,
            @RequestParam(required = false) UUID stockLocationId,
            @RequestParam(required = false) String movementType) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<StockMovementEntity> result = stockMovementService.listMovements(
                inventoryItemId,
                stockLocationId,
                movementType,
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return labeledMovements(result);
    }

    @GetMapping("/balances/low-stock")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.movement.read\")")
    PagedStockBalancesResponse listLowStock(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<StockBalanceEntity> result =
                stockMovementService.listLowStock(PageRequest.of(page, safeSize));
        return labeledBalances(result);
    }

    @GetMapping("/balances")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.movement.read\")")
    PagedStockBalancesResponse listBalances(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID inventoryItemId,
            @RequestParam(required = false) UUID stockLocationId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<StockBalanceEntity> result = stockMovementService.listBalances(
                inventoryItemId, stockLocationId, PageRequest.of(page, safeSize));
        return labeledBalances(result);
    }

    @PostMapping("/movements/receipt")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.movement.manage\")")
    StockMovementResponse recordReceipt(@Valid @RequestBody QuantityMovementRequest request) {
        return StockMovementResponse.from(stockMovementService.recordReceipt(
                request.inventoryItemId(),
                request.stockLocationId(),
                request.quantity(),
                request.referenceNumber(),
                request.notes()));
    }

    @PostMapping("/movements/issue")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.movement.manage\")")
    StockMovementResponse recordIssue(@Valid @RequestBody QuantityMovementRequest request) {
        return StockMovementResponse.from(stockMovementService.recordIssue(
                request.inventoryItemId(),
                request.stockLocationId(),
                request.quantity(),
                request.referenceNumber(),
                request.notes()));
    }

    @PostMapping("/movements/transfer")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.movement.manage\")")
    TransferMovementsResponse recordTransfer(@Valid @RequestBody TransferMovementRequest request) {
        StockMovementService.TransferMovements movements = stockMovementService.recordTransfer(
                request.inventoryItemId(),
                request.fromLocationId(),
                request.toLocationId(),
                request.quantity(),
                request.referenceNumber(),
                request.notes());
        return TransferMovementsResponse.from(movements);
    }

    @PostMapping("/movements/adjustment")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.movement.manage\")")
    StockMovementResponse recordAdjustment(@Valid @RequestBody AdjustmentMovementRequest request) {
        return StockMovementResponse.from(stockMovementService.recordAdjustment(
                request.inventoryItemId(),
                request.stockLocationId(),
                request.quantity(),
                request.increase(),
                request.referenceNumber(),
                request.notes()));
    }

    private PagedStockMovementsResponse labeledMovements(Page<StockMovementEntity> page) {
        Map<UUID, InventoryItemLookupApi.ItemLabel> items = itemLabels(
                page.getContent().stream().map(StockMovementEntity::getInventoryItemId).toList());
        Map<UUID, String> locations = stockLocationManagementService.locationNames(
                page.getContent().stream().map(StockMovementEntity::getStockLocationId).toList());
        return new PagedStockMovementsResponse(
                page.getContent().stream()
                        .map(entity -> StockMovementResponse.from(entity, items, locations))
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    private PagedStockBalancesResponse labeledBalances(Page<StockBalanceEntity> page) {
        Map<UUID, InventoryItemLookupApi.ItemLabel> items = itemLabels(page.getContent().stream()
                .map(entity -> entity.getId().getInventoryItemId())
                .toList());
        Map<UUID, String> locations = stockLocationManagementService.locationNames(page.getContent().stream()
                .map(entity -> entity.getId().getStockLocationId())
                .toList());
        return new PagedStockBalancesResponse(
                page.getContent().stream()
                        .map(entity -> StockBalanceResponse.from(entity, items, locations))
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    private Map<UUID, InventoryItemLookupApi.ItemLabel> itemLabels(Collection<UUID> itemIds) {
        return inventoryItemLookupApi.labelsForItems(TenantContext.requireTenantId(), itemIds);
    }

    public record QuantityMovementRequest(
            @NotNull UUID inventoryItemId,
            @NotNull UUID stockLocationId,
            @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal quantity,
            @Size(max = 150) String referenceNumber,
            @Size(max = 2000) String notes) {}

    public record TransferMovementRequest(
            @NotNull UUID inventoryItemId,
            @NotNull UUID fromLocationId,
            @NotNull UUID toLocationId,
            @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal quantity,
            @Size(max = 150) String referenceNumber,
            @Size(max = 2000) String notes) {}

    public record AdjustmentMovementRequest(
            @NotNull UUID inventoryItemId,
            @NotNull UUID stockLocationId,
            @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal quantity,
            boolean increase,
            @Size(max = 150) String referenceNumber,
            @Size(max = 2000) String notes) {}

    public record StockMovementResponse(
            UUID id,
            UUID inventoryItemId,
            String itemCode,
            String itemName,
            UUID stockLocationId,
            String locationName,
            String movementType,
            BigDecimal quantity,
            String referenceNumber,
            UUID performedBy,
            UUID relatedMovementId,
            String notes,
            Instant createdAt) {

        static StockMovementResponse from(StockMovementEntity entity) {
            return from(entity, Map.of(), Map.of());
        }

        static StockMovementResponse from(
                StockMovementEntity entity,
                Map<UUID, InventoryItemLookupApi.ItemLabel> items,
                Map<UUID, String> locations) {
            InventoryItemLookupApi.ItemLabel item = items.get(entity.getInventoryItemId());
            return new StockMovementResponse(
                    entity.getId(),
                    entity.getInventoryItemId(),
                    item == null ? null : item.itemCode(),
                    item == null ? null : item.name(),
                    entity.getStockLocationId(),
                    locations.get(entity.getStockLocationId()),
                    entity.getMovementType(),
                    entity.getQuantity(),
                    entity.getReferenceNumber(),
                    entity.getPerformedBy(),
                    entity.getRelatedMovementId(),
                    entity.getNotes(),
                    entity.getCreatedAt());
        }
    }

    public record TransferMovementsResponse(StockMovementResponse transferOut, StockMovementResponse transferIn) {

        static TransferMovementsResponse from(StockMovementService.TransferMovements movements) {
            return new TransferMovementsResponse(
                    StockMovementResponse.from(movements.transferOut()),
                    StockMovementResponse.from(movements.transferIn()));
        }
    }

    public record StockBalanceResponse(
            UUID inventoryItemId,
            String itemCode,
            String itemName,
            UUID stockLocationId,
            String locationName,
            BigDecimal quantityOnHand,
            BigDecimal quantityReserved,
            Instant updatedAt) {

        static StockBalanceResponse from(StockBalanceEntity entity) {
            return from(entity, Map.of(), Map.of());
        }

        static StockBalanceResponse from(
                StockBalanceEntity entity,
                Map<UUID, InventoryItemLookupApi.ItemLabel> items,
                Map<UUID, String> locations) {
            InventoryItemLookupApi.ItemLabel item = items.get(entity.getId().getInventoryItemId());
            return new StockBalanceResponse(
                    entity.getId().getInventoryItemId(),
                    item == null ? null : item.itemCode(),
                    item == null ? null : item.name(),
                    entity.getId().getStockLocationId(),
                    locations.get(entity.getId().getStockLocationId()),
                    entity.getQuantityOnHand(),
                    entity.getQuantityReserved(),
                    entity.getUpdatedAt());
        }
    }

    public record PagedStockMovementsResponse(
            java.util.List<StockMovementResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedStockMovementsResponse from(Page<StockMovementEntity> page) {
            return new PagedStockMovementsResponse(
                    page.getContent().stream().map(StockMovementResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    public record PagedStockBalancesResponse(
            java.util.List<StockBalanceResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedStockBalancesResponse from(Page<StockBalanceEntity> page) {
            return new PagedStockBalancesResponse(
                    page.getContent().stream().map(StockBalanceResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}