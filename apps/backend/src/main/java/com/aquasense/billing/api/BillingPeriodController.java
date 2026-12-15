package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingPeriodManagementService;
import com.aquasense.billing.infrastructure.BillingPeriodEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing-periods")
public class BillingPeriodController {

    private static final int MAX_PAGE_SIZE = 100;

    private final BillingPeriodManagementService managementService;

    public BillingPeriodController(BillingPeriodManagementService managementService) {
        this.managementService = managementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.period.read')")
    PagedBillingPeriodResponse list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<BillingPeriodEntity> result = managementService.list(
                PageRequest.of(page, safeSize, Sort.by("startDate").descending()));
        return PagedBillingPeriodResponse.from(result);
    }

    @GetMapping("/{billingPeriodId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.period.read')")
    BillingPeriodResponse get(@PathVariable UUID billingPeriodId) {
        return BillingPeriodResponse.from(managementService.get(billingPeriodId));
    }

    @PostMapping("/{billingPeriodId}/close")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.period.manage')")
    BillingPeriodResponse close(@PathVariable UUID billingPeriodId) {
        return BillingPeriodResponse.from(managementService.close(billingPeriodId));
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

    public record PagedBillingPeriodResponse(
            java.util.List<BillingPeriodResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {
        static PagedBillingPeriodResponse from(Page<BillingPeriodEntity> page) {
            return new PagedBillingPeriodResponse(
                    page.getContent().stream().map(BillingPeriodResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}