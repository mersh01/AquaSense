package com.aquasense.inventory.api;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.inventory.application.CustomerMaterialRegistrationService;
import com.aquasense.inventory.application.InventorySerialUnitService;
import com.aquasense.inventory.infrastructure.CustomerMaterialEntity;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/customer-materials")
public class CustomerMaterialController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CustomerMaterialRegistrationService customerMaterialRegistrationService;
    private final InventoryItemLookupApi inventoryItemLookupApi;
    private final InventorySerialUnitService inventorySerialUnitService;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;

    public CustomerMaterialController(
            CustomerMaterialRegistrationService customerMaterialRegistrationService,
            InventoryItemLookupApi inventoryItemLookupApi,
            InventorySerialUnitService inventorySerialUnitService,
            ServiceConnectionQueryApi serviceConnectionQueryApi) {
        this.customerMaterialRegistrationService = customerMaterialRegistrationService;
        this.inventoryItemLookupApi = inventoryItemLookupApi;
        this.inventorySerialUnitService = inventorySerialUnitService;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.read\") or @permissionAuthorizer.hasTenantPermission(\"connection.read\")")
    PagedCustomerMaterialsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) UUID customerId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<CustomerMaterialEntity> result = customerMaterialRegistrationService.list(
                serviceConnectionId,
                customerId,
                PageRequest.of(page, safeSize, Sort.by("registeredAt").descending()));
        UUID tenantId = TenantContext.requireTenantId();
        Map<UUID, InventoryItemLookupApi.ItemLabel> itemLabels = inventoryItemLookupApi.labelsForItems(
                tenantId, result.getContent().stream().map(CustomerMaterialEntity::getInventoryItemId).toList());
        Map<UUID, String> serialNumbers = inventorySerialUnitService.serialNumbers(
                result.getContent().stream()
                        .map(CustomerMaterialEntity::getSerialUnitId)
                        .filter(Objects::nonNull)
                        .toList());
        Map<UUID, String> connectionNumbers = serviceConnectionQueryApi.connectionNumbers(
                tenantId, result.getContent().stream().map(CustomerMaterialEntity::getServiceConnectionId).toList());
        return PagedCustomerMaterialsResponse.from(result, itemLabels, serialNumbers, connectionNumbers);
    }

    public record CustomerMaterialResponse(
            UUID id,
            UUID customerId,
            UUID serviceConnectionId,
            UUID inventoryItemId,
            UUID serialUnitId,
            UUID deviceId,
            BigDecimal quantity,
            UUID workOrderId,
            UUID stockMovementId,
            UUID fieldReviewId,
            String registrationSource,
            Instant registeredAt,
            UUID registeredByUserId,
            String itemCode,
            String itemName,
            String serialNumber,
            String connectionNumber) {

        static CustomerMaterialResponse from(
                CustomerMaterialEntity entity,
                InventoryItemLookupApi.ItemLabel label,
                String serialNumber,
                String connectionNumber) {
            return new CustomerMaterialResponse(
                    entity.getId(),
                    entity.getCustomerId(),
                    entity.getServiceConnectionId(),
                    entity.getInventoryItemId(),
                    entity.getSerialUnitId(),
                    entity.getDeviceId(),
                    entity.getQuantity(),
                    entity.getWorkOrderId(),
                    entity.getStockMovementId(),
                    entity.getFieldReviewId(),
                    entity.getRegistrationSource(),
                    entity.getRegisteredAt(),
                    entity.getRegisteredByUserId(),
                    label == null ? null : label.itemCode(),
                    label == null ? null : label.name(),
                    serialNumber,
                    connectionNumber);
        }
    }

    public record PagedCustomerMaterialsResponse(
            List<CustomerMaterialResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedCustomerMaterialsResponse from(
                Page<CustomerMaterialEntity> page,
                Map<UUID, InventoryItemLookupApi.ItemLabel> itemLabels,
                Map<UUID, String> serialNumbers,
                Map<UUID, String> connectionNumbers) {
            return new PagedCustomerMaterialsResponse(
                    page.getContent().stream()
                            .map(entity -> CustomerMaterialResponse.from(
                                    entity,
                                    itemLabels.get(entity.getInventoryItemId()),
                                    entity.getSerialUnitId() == null
                                            ? null
                                            : serialNumbers.get(entity.getSerialUnitId()),
                                    connectionNumbers.get(entity.getServiceConnectionId())))
                            .toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}
