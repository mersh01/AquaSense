package com.aquasense.inventory.api;

import com.aquasense.inventory.application.CustomerMaterialRegistrationService;
import com.aquasense.inventory.infrastructure.CustomerMaterialEntity;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/customer-materials")
public class CustomerMaterialController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CustomerMaterialRegistrationService customerMaterialRegistrationService;

    public CustomerMaterialController(CustomerMaterialRegistrationService customerMaterialRegistrationService) {
        this.customerMaterialRegistrationService = customerMaterialRegistrationService;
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
        return PagedCustomerMaterialsResponse.from(result);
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
            UUID registeredByUserId) {

        static CustomerMaterialResponse from(CustomerMaterialEntity entity) {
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
                    entity.getRegisteredByUserId());
        }
    }

    public record PagedCustomerMaterialsResponse(
            List<CustomerMaterialResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedCustomerMaterialsResponse from(Page<CustomerMaterialEntity> page) {
            return new PagedCustomerMaterialsResponse(
                    page.getContent().stream().map(CustomerMaterialResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}