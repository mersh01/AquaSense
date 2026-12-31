package com.aquasense.inventory.api;

import com.aquasense.inventory.application.StockLocationManagementService;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/locations")
public class StockLocationController {

    private static final int MAX_PAGE_SIZE = 100;

    private final StockLocationManagementService stockLocationManagementService;

    public StockLocationController(StockLocationManagementService stockLocationManagementService) {
        this.stockLocationManagementService = stockLocationManagementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.location.read\")")
    PagedStockLocationsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID organizationUnitId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<StockLocationEntity> result = stockLocationManagementService.search(
                q, status, organizationUnitId, PageRequest.of(page, safeSize, Sort.by("name").ascending()));
        return PagedStockLocationsResponse.from(result);
    }

    @GetMapping("/{locationId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.location.read\")")
    StockLocationResponse get(@PathVariable UUID locationId) {
        return StockLocationResponse.from(stockLocationManagementService.get(locationId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.location.manage\")")
    StockLocationResponse create(@Valid @RequestBody CreateStockLocationRequest request) {
        StockLocationEntity created = stockLocationManagementService.create(
                request.organizationUnitId(), request.name(), request.code());
        return StockLocationResponse.from(created);
    }

    @PatchMapping("/{locationId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.location.manage\")")
    StockLocationResponse update(
            @PathVariable UUID locationId, @Valid @RequestBody UpdateStockLocationRequest request) {
        StockLocationEntity updated =
                stockLocationManagementService.update(locationId, request.name(), request.status());
        return StockLocationResponse.from(updated);
    }

    public record CreateStockLocationRequest(
            @NotNull UUID organizationUnitId,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 100) String code) {}

    public record UpdateStockLocationRequest(
            @Size(max = 150) String name, @Pattern(regexp = "ACTIVE|INACTIVE") String status) {}

    public record StockLocationResponse(
            UUID id,
            UUID organizationUnitId,
            String name,
            String code,
            String status,
            Instant createdAt,
            Instant updatedAt,
            String locationType,
            UUID holderUserId) {

        static StockLocationResponse from(StockLocationEntity entity) {
            return new StockLocationResponse(
                    entity.getId(),
                    entity.getOrganizationUnitId(),
                    entity.getName(),
                    entity.getCode(),
                    entity.getStatus(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt(),
                    entity.getLocationType(),
                    entity.getHolderUserId());
        }
    }

    public record PagedStockLocationsResponse(
            java.util.List<StockLocationResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedStockLocationsResponse from(Page<StockLocationEntity> page) {
            return new PagedStockLocationsResponse(
                    page.getContent().stream().map(StockLocationResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}