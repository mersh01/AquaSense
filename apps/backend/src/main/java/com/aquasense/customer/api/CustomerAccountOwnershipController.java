package com.aquasense.customer.api;

import com.aquasense.customer.application.CustomerAccountOwnershipService;
import com.aquasense.customer.infrastructure.CustomerAccountOwnershipHistoryEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer-accounts/{accountId}/ownership-history")
public class CustomerAccountOwnershipController {

    private final CustomerAccountOwnershipService ownershipService;

    public CustomerAccountOwnershipController(CustomerAccountOwnershipService ownershipService) {
        this.ownershipService = ownershipService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.read')")
    List<OwnershipPeriodResponse> list(@PathVariable UUID accountId) {
        return ownershipService.listOwnershipHistory(accountId).stream()
                .map(OwnershipPeriodResponse::from)
                .toList();
    }

    public record OwnershipPeriodResponse(
            UUID id,
            UUID customerId,
            Instant effectiveFrom,
            Instant effectiveUntil,
            String transferReason,
            UUID transferredByUserId) {
        static OwnershipPeriodResponse from(CustomerAccountOwnershipHistoryEntity entity) {
            return new OwnershipPeriodResponse(
                    entity.getId(),
                    entity.getCustomerId(),
                    entity.getEffectiveFrom(),
                    entity.getEffectiveUntil(),
                    entity.getTransferReason(),
                    entity.getTransferredByUserId());
        }
    }
}