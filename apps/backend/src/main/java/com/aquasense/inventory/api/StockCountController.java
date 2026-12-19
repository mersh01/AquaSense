package com.aquasense.inventory.api;

import com.aquasense.inventory.application.StockCountManagementService;
import com.aquasense.inventory.infrastructure.StockCountLineEntity;
import com.aquasense.inventory.infrastructure.StockCountSessionEntity;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/stock-counts")
public class StockCountController {

    private static final int MAX_PAGE_SIZE = 100;

    private final StockCountManagementService stockCountManagementService;

    public StockCountController(StockCountManagementService stockCountManagementService) {
        this.stockCountManagementService = stockCountManagementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.read\")")
    PagedStockCountSessionsResponse list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<StockCountSessionEntity> result = stockCountManagementService.listSessions(
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return PagedStockCountSessionsResponse.from(result);
    }

    @GetMapping("/{sessionId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.read\")")
    StockCountSessionDetailResponse get(@PathVariable UUID sessionId) {
        return StockCountSessionDetailResponse.from(stockCountManagementService.getSession(sessionId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.manage\")")
    StockCountSessionResponse create(@Valid @RequestBody CreateStockCountSessionRequest request) {
        return StockCountSessionResponse.from(
                stockCountManagementService.createSession(request.stockLocationId()));
    }

    @PostMapping("/{sessionId}/lines")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.manage\")")
    StockCountLineResponse upsertLine(
            @PathVariable UUID sessionId, @Valid @RequestBody UpsertStockCountLineRequest request) {
        return StockCountLineResponse.from(stockCountManagementService.upsertLine(
                sessionId, request.inventoryItemId(), request.countedQuantity()));
    }

    @PostMapping("/{sessionId}/submit")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.manage\")")
    StockCountSessionResponse submit(@PathVariable UUID sessionId) {
        return StockCountSessionResponse.from(stockCountManagementService.submitSession(sessionId));
    }

    @PostMapping("/{sessionId}/lines/{lineId}/approve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.approve\")")
    StockCountLineResponse approveLine(@PathVariable UUID sessionId, @PathVariable UUID lineId) {
        return StockCountLineResponse.from(stockCountManagementService.approveLine(sessionId, lineId));
    }

    @PostMapping("/{sessionId}/lines/{lineId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.stockcount.approve\")")
    StockCountLineResponse rejectLine(
            @PathVariable UUID sessionId,
            @PathVariable UUID lineId,
            @Valid @RequestBody RejectStockCountLineRequest request) {
        return StockCountLineResponse.from(
                stockCountManagementService.rejectLine(sessionId, lineId, request.reason()));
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
            Instant createdAt) {

        static StockCountSessionResponse from(StockCountSessionEntity entity) {
            return new StockCountSessionResponse(
                    entity.getId(),
                    entity.getStockLocationId(),
                    entity.getStatus(),
                    entity.getCreatedBy(),
                    entity.getSubmittedAt(),
                    entity.getCreatedAt());
        }
    }

    public record StockCountLineResponse(
            UUID id,
            UUID inventoryItemId,
            BigDecimal systemQuantityOnHand,
            BigDecimal countedQuantity,
            BigDecimal varianceQuantity,
            String lineStatus,
            UUID adjustmentMovementId) {

        static StockCountLineResponse from(StockCountLineEntity entity) {
            return new StockCountLineResponse(
                    entity.getId(),
                    entity.getInventoryItemId(),
                    entity.getSystemQuantityOnHand(),
                    entity.getCountedQuantity(),
                    entity.getVarianceQuantity(),
                    entity.getLineStatus(),
                    entity.getAdjustmentMovementId());
        }
    }

    public record StockCountSessionDetailResponse(StockCountSessionResponse session, List<StockCountLineResponse> lines) {

        static StockCountSessionDetailResponse from(StockCountManagementService.SessionDetail detail) {
            return new StockCountSessionDetailResponse(
                    StockCountSessionResponse.from(detail.session()),
                    detail.lines().stream().map(StockCountLineResponse::from).toList());
        }
    }

    public record PagedStockCountSessionsResponse(
            List<StockCountSessionResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedStockCountSessionsResponse from(Page<StockCountSessionEntity> page) {
            return new PagedStockCountSessionsResponse(
                    page.getContent().stream().map(StockCountSessionResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}