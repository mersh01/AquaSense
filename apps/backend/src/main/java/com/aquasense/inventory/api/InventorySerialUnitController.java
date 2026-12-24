package com.aquasense.inventory.api;

import com.aquasense.inventory.application.InventorySerialUnitService;
import com.aquasense.inventory.infrastructure.InventorySerialUnitEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/serials")
public class InventorySerialUnitController {

    private static final int MAX_PAGE_SIZE = 100;

    private final InventorySerialUnitService inventorySerialUnitService;

    public InventorySerialUnitController(InventorySerialUnitService inventorySerialUnitService) {
        this.inventorySerialUnitService = inventorySerialUnitService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.serial.read\")")
    PagedSerialUnitsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID inventoryItemId,
            @RequestParam(required = false) UUID stockLocationId,
            @RequestParam(required = false) String status) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<InventorySerialUnitEntity> result = inventorySerialUnitService.search(
                q,
                inventoryItemId,
                stockLocationId,
                status,
                PageRequest.of(page, safeSize, Sort.by("serialNumber").ascending()));
        return PagedSerialUnitsResponse.from(result);
    }

    @GetMapping("/{unitId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.serial.read\")")
    SerialUnitResponse get(@PathVariable UUID unitId) {
        return SerialUnitResponse.from(inventorySerialUnitService.get(unitId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.serial.manage\")")
    SerialUnitResponse receive(@Valid @RequestBody ReceiveSerialUnitRequest request) {
        return SerialUnitResponse.from(inventorySerialUnitService.receive(
                request.inventoryItemId(),
                request.stockLocationId(),
                request.serialNumber(),
                request.referenceNumber()));
    }

    @PostMapping("/{unitId}/transfer")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.serial.manage\")")
    SerialUnitResponse transfer(
            @PathVariable UUID unitId, @Valid @RequestBody TransferSerialUnitRequest request) {
        return SerialUnitResponse.from(inventorySerialUnitService.transfer(
                unitId, request.toStockLocationId(), request.referenceNumber()));
    }

    @PostMapping("/{unitId}/link-device")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.serial.manage\")")
    SerialUnitResponse linkDevice(
            @PathVariable UUID unitId,
            @RequestParam(defaultValue = "true") boolean issue,
            @Valid @RequestBody LinkDeviceRequest request) {
        return SerialUnitResponse.from(issue
                ? inventorySerialUnitService.linkToDevice(unitId, request.deviceId())
                : inventorySerialUnitService.prepareForField(unitId, request.deviceId()));
    }

    public record ReceiveSerialUnitRequest(
            @NotNull UUID inventoryItemId,
            @NotNull UUID stockLocationId,
            @NotBlank @Size(max = 150) String serialNumber,
            @Size(max = 150) String referenceNumber) {}

    public record LinkDeviceRequest(@NotNull UUID deviceId) {}

    public record TransferSerialUnitRequest(
            @NotNull UUID toStockLocationId, @Size(max = 150) String referenceNumber) {}

    public record SerialUnitResponse(
            UUID id,
            UUID inventoryItemId,
            String serialNumber,
            UUID stockLocationId,
            String status,
            UUID deviceId,
            Instant linkedAt,
            Instant createdAt,
            Instant updatedAt) {

        static SerialUnitResponse from(InventorySerialUnitEntity entity) {
            return new SerialUnitResponse(
                    entity.getId(),
                    entity.getInventoryItemId(),
                    entity.getSerialNumber(),
                    entity.getStockLocationId(),
                    entity.getStatus(),
                    entity.getDeviceId(),
                    entity.getLinkedAt(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt());
        }
    }

    public record PagedSerialUnitsResponse(
            java.util.List<SerialUnitResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedSerialUnitsResponse from(Page<InventorySerialUnitEntity> page) {
            return new PagedSerialUnitsResponse(
                    page.getContent().stream().map(SerialUnitResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}