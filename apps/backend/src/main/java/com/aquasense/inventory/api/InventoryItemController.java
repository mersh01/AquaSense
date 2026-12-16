package com.aquasense.inventory.api;

import com.aquasense.inventory.application.InventoryItemManagementService;
import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/items")
public class InventoryItemController {

    private static final int MAX_PAGE_SIZE = 100;

    private final InventoryItemManagementService inventoryItemManagementService;

    public InventoryItemController(InventoryItemManagementService inventoryItemManagementService) {
        this.inventoryItemManagementService = inventoryItemManagementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.item.read\")")
    PagedInventoryItemsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<InventoryItemEntity> result = inventoryItemManagementService.search(
                q, status, category, PageRequest.of(page, safeSize, Sort.by("name").ascending()));
        return PagedInventoryItemsResponse.from(result);
    }

    @GetMapping("/{itemId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.item.read\")")
    InventoryItemResponse get(@PathVariable UUID itemId) {
        return InventoryItemResponse.from(inventoryItemManagementService.get(itemId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.item.manage\")")
    InventoryItemResponse create(@Valid @RequestBody CreateInventoryItemRequest request) {
        InventoryItemEntity created = inventoryItemManagementService.create(
                request.itemCode(),
                request.name(),
                request.category(),
                request.unitOfMeasure(),
                request.tracksSerial() != null && request.tracksSerial(),
                request.minimumStock());
        return InventoryItemResponse.from(created);
    }

    @PatchMapping("/{itemId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.item.manage\")")
    InventoryItemResponse update(
            @PathVariable UUID itemId, @Valid @RequestBody UpdateInventoryItemRequest request) {
        InventoryItemEntity updated = inventoryItemManagementService.update(
                itemId,
                request.name(),
                request.category(),
                request.unitOfMeasure(),
                request.tracksSerial(),
                request.minimumStock(),
                request.status());
        return InventoryItemResponse.from(updated);
    }

    public record CreateInventoryItemRequest(
            @NotBlank @Size(max = 100) String itemCode,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 100) String category,
            @NotBlank @Size(max = 30) String unitOfMeasure,
            Boolean tracksSerial,
            BigDecimal minimumStock) {}

    public record UpdateInventoryItemRequest(
            @Size(max = 200) String name,
            @Size(max = 100) String category,
            @Size(max = 30) String unitOfMeasure,
            Boolean tracksSerial,
            BigDecimal minimumStock,
            @Pattern(regexp = "ACTIVE|INACTIVE") String status) {}

    public record InventoryItemResponse(
            UUID id,
            String itemCode,
            String name,
            String category,
            String unitOfMeasure,
            boolean tracksSerial,
            BigDecimal minimumStock,
            String status,
            Instant createdAt,
            Instant updatedAt) {

        static InventoryItemResponse from(InventoryItemEntity entity) {
            return new InventoryItemResponse(
                    entity.getId(),
                    entity.getItemCode(),
                    entity.getName(),
                    entity.getCategory(),
                    entity.getUnitOfMeasure(),
                    entity.isTracksSerial(),
                    entity.getMinimumStock(),
                    entity.getStatus(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt());
        }
    }

    public record PagedInventoryItemsResponse(
            java.util.List<InventoryItemResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedInventoryItemsResponse from(Page<InventoryItemEntity> page) {
            return new PagedInventoryItemsResponse(
                    page.getContent().stream().map(InventoryItemResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}