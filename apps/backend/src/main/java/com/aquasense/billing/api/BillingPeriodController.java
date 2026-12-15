package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingPeriodManagementService;
import com.aquasense.billing.infrastructure.BillingPeriodEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing-periods")
public class BillingPeriodController {

    private final BillingPeriodManagementService managementService;

    public BillingPeriodController(BillingPeriodManagementService managementService) {
        this.managementService = managementService;
    }

    @GetMapping("/{billingPeriodId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.period.read')")
    BillingPeriodResponse get(@PathVariable UUID billingPeriodId) {
        return BillingPeriodResponse.from(managementService.get(billingPeriodId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.period.manage')")
    BillingPeriodResponse create(@Valid @RequestBody CreateBillingPeriodRequest request) {
        return BillingPeriodResponse.from(managementService.create(
                request.name(), request.startDate(), request.endDate()));
    }

    public record CreateBillingPeriodRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate) {}

    public record BillingPeriodResponse(
            UUID id,
            String name,
            LocalDate startDate,
            LocalDate endDate,
            String status,
            Instant createdAt) {
        static BillingPeriodResponse from(BillingPeriodEntity entity) {
            return new BillingPeriodResponse(
                    entity.getId(),
                    entity.getName(),
                    entity.getStartDate(),
                    entity.getEndDate(),
                    entity.getStatus(),
                    entity.getCreatedAt());
        }
    }
}