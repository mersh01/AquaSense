package com.aquasense.inventory.api;

import com.aquasense.inventory.application.StockCountManagementService;
import com.aquasense.inventory.application.StockLocationManagementService;
import com.aquasense.inventory.infrastructure.StockCountLineEntity;
import com.aquasense.inventory.infrastructure.StockCountSessionEntity;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/stock-counts")
public class StockCountController {

    private static final int MAX_PAGE_SIZE = 100;

    private final StockCountManagementService stockCountManagementService;
    private final StockLocationManagementService stockLocationManagementService;
    private final InventoryItemLookupApi inventoryItemLookupApi;

    public StockCountController(
            StockCountManagementService stockCountManagementService,
            StockLocationManagementService stockLocationManagementService,
            InventoryItemLookupApi inventoryItemLookupApi) {
        this.stockCountManagementService = stockCountManagementService;
        this.stockLocationManagementService = stockLocationManagementService;
        this.inventoryItemLookupApi = inventoryItemLookupApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.read\")")
    PagedStockCountSessionsResponse list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<StockCountSessionEntity> result = stockCountManagementService.listSessions(
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        Map<UUID, String> locationNames = stockLocationManagementService.locationNames(
                result.getContent().stream().map(StockCountSessionEntity::getStockLocationId).toList());
        return PagedStockCountSessionsResponse.from(result, locationNames);
    }

    @GetMapping("/{sessionId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.read\")")
    StockCountSessionDetailResponse get(@PathVariable UUID sessionId) {
        return labeledDetail(stockCountManagementService.getSession(sessionId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.manage\")")
    StockCountSessionResponse create(@Valid @RequestBody CreateStockCountSessionRequest request) {
        return labeledSession(stockCountManagementService.createSession(request.stockLocationId()));
    }

    @PostMapping("/{sessionId}/lines")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.manage\")")
    StockCountLineResponse upsertLine(
            @PathVariable UUID sessionId, @Valid @RequestBody UpsertStockCountLineRequest request) {
        return labeledLine(stockCountManagementService.upsertLine(
                sessionId, request.inventoryItemId(), request.countedQuantity()));
    }

    @PostMapping("/{sessionId}/submit")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.manage\")")
    StockCountSessionResponse submit(@PathVariable UUID sessionId) {
        return labeledSession(stockCountManagementService.submitSession(sessionId));
    }

    @PostMapping("/{sessionId}/lines/{lineId}/approve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.approve\")")
    StockCountLineResponse approveLine(@PathVariable UUID sessionId, @PathVariable UUID lineId) {
        return labeledLine(stockCountManagementService.approveLine(sessionId, lineId));
    }

    @PostMapping("/{sessionId}/lines/{lineId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.approve\")")
    StockCountLineResponse rejectLine(
            @PathVariable UUID sessionId,
            @PathVariable UUID lineId,
            @Valid @RequestBody RejectStockCountLineRequest request) {
        return labeledLine(stockCountManagementService.rejectLine(sessionId, lineId, request.reason()));
    }

    public record RejectStockCountLineRequest(@NotBlank String reason) {}

    public record CreateStockCountSessionRequest(@NotNull UUID stockLocationId) {}

    public record UpsertStockCountLineRequest(
            @NotNull UUID inventoryItemId,
            @NotNull @PositiveOrZero @Digits(integer = 16, fraction = 4) BigDecimal countedQuantity) {}

    public record StockCountSessionResponse(
            UUID id,
            UUID stockLocationId,
            String status,
            UUID createdBy,
            Instant submittedAt,
            Instant createdAt,
            String stockLocationName) {

        static StockCountSessionResponse from(StockCountSessionEntity entity, String stockLocationName) {
            return new StockCountSessionResponse(
                    entity.getId(),
                    entity.getStockLocationId(),
                    entity.getStatus(),
                    entity.getCreatedBy(),
                    entity.getSubmittedAt(),
                    entity.getCreatedAt(),
                    stockLocationName);
        }
    }

    public record StockCountLineResponse(
            UUID id,
            UUID inventoryItemId,
            BigDecimal systemQuantityOnHand,
            BigDecimal countedQuantity,
            BigDecimal varianceQuantity,
            String lineStatus,
            UUID adjustmentMovementId,
            String itemCode,
            String itemName) {

        static StockCountLineResponse from(
                StockCountLineEntity entity, InventoryItemLookupApi.ItemLabel label) {
            return new StockCountLineResponse(
                    entity.getId(),
                    entity.getInventoryItemId(),
                    entity.getSystemQuantityOnHand(),
                    entity.getCountedQuantity(),
                    entity.getVarianceQuantity(),
                    entity.getLineStatus(),
                    entity.getAdjustmentMovementId(),
                    label == null ? null : label.itemCode(),
                    label == null ? null : label.name());
        }
    }

    public record StockCountSessionDetailResponse(StockCountSessionResponse session, List<StockCountLineResponse> lines) {}

    public record PagedStockCountSessionsResponse(
            List<StockCountSessionResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedStockCountSessionsResponse from(Page<StockCountSessionEntity> page, Map<UUID, String> locationNames) {
            return new PagedStockCountSessionsResponse(
                    page.getContent().stream()
                            .map(entity -> StockCountSessionResponse.from(
                                    entity, locationNames.get(entity.getStockLocationId())))
                            .toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    private StockCountSessionResponse labeledSession(StockCountSessionEntity session) {
        return StockCountSessionResponse.from(
                session,
                stockLocationManagementService.locationNames(List.of(session.getStockLocationId()))
                        .get(session.getStockLocationId()));
    }

    private StockCountLineResponse labeledLine(StockCountLineEntity line) {
        return StockCountLineResponse.from(
                line,
                inventoryItemLookupApi
                        .labelsForItems(TenantContext.requireTenantId(), List.of(line.getInventoryItemId()))
                        .get(line.getInventoryItemId()));
    }

    private StockCountSessionDetailResponse labeledDetail(StockCountManagementService.SessionDetail detail) {
        Map<UUID, InventoryItemLookupApi.ItemLabel> labels = inventoryItemLookupApi.labelsForItems(
                TenantContext.requireTenantId(),
                detail.lines().stream().map(StockCountLineEntity::getInventoryItemId).toList());
        return new StockCountSessionDetailResponse(
                labeledSession(detail.session()),
                detail.lines().stream()
                        .map(line -> StockCountLineResponse.from(line, labels.get(line.getInventoryItemId())))
                        .toList());
    }
}