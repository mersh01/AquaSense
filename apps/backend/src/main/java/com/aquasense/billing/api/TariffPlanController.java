package com.aquasense.billing.api;

import com.aquasense.billing.application.InvalidTariffException;
import com.aquasense.billing.application.TariffPlanManagementService;
import com.aquasense.billing.infrastructure.TariffPlanEntity;
import com.aquasense.billing.infrastructure.TariffRuleEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/v1/tariff-plans")
public class TariffPlanController {

    private static final int MAX_PAGE_SIZE = 100;

    private final TariffPlanManagementService tariffPlanManagementService;

    public TariffPlanController(TariffPlanManagementService tariffPlanManagementService) {
        this.tariffPlanManagementService = tariffPlanManagementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('tariff.read')")
    PagedTariffPlanResponse list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<TariffPlanEntity> result = tariffPlanManagementService.list(
                PageRequest.of(page, safeSize, Sort.by("effectiveFrom").descending()));
        return PagedTariffPlanResponse.from(result);
    }

    @GetMapping("/{tariffPlanId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('tariff.read')")
    TariffPlanDetailResponse get(@PathVariable UUID tariffPlanId) {
        return TariffPlanDetailResponse.from(tariffPlanManagementService.get(tariffPlanId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('tariff.manage')")
    TariffPlanDetailResponse create(@Valid @RequestBody CreateTariffPlanRequest request) {
        if (request.tiers() != null && !request.tiers().isEmpty()) {
            List<TariffPlanManagementService.TierDefinition> tierDefinitions = request.tiers().stream()
                    .map(tier -> new TariffPlanManagementService.TierDefinition(
                            tier.minimumUsage(), tier.maximumUsage(), tier.unitPrice()))
                    .toList();
            return TariffPlanDetailResponse.from(tariffPlanManagementService.createTiered(
                    request.name(),
                    request.code(),
                    request.description(),
                    request.effectiveFrom(),
                    request.effectiveUntil(),
                    request.fixedCharge(),
                    request.customerClass(),
                    tierDefinitions));
        }
        if (request.unitPrice() == null) {
            throw new InvalidTariffException("unitPrice is required when tiers are not provided");
        }
        return TariffPlanDetailResponse.from(tariffPlanManagementService.create(
                request.name(),
                request.code(),
                request.description(),
                request.effectiveFrom(),
                request.effectiveUntil(),
                request.unitPrice(),
                request.fixedCharge(),
                request.customerClass()));
    }

    @PostMapping("/{tariffPlanId}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('tariff.manage')")
    TariffPlanDetailResponse createVersion(
            @PathVariable UUID tariffPlanId, @Valid @RequestBody CreateTariffVersionRequest request) {
        if (request.tiers() != null && !request.tiers().isEmpty()) {
            List<TariffPlanManagementService.TierDefinition> tierDefinitions = request.tiers().stream()
                    .map(tier -> new TariffPlanManagementService.TierDefinition(
                            tier.minimumUsage(), tier.maximumUsage(), tier.unitPrice()))
                    .toList();
            return TariffPlanDetailResponse.from(tariffPlanManagementService.createTieredSuccessorVersion(
                    tariffPlanId,
                    request.effectiveFrom(),
                    request.fixedCharge(),
                    request.name(),
                    tierDefinitions));
        }
        if (request.unitPrice() == null) {
            throw new InvalidTariffException("unitPrice is required when tiers are not provided");
        }
        return TariffPlanDetailResponse.from(tariffPlanManagementService.createLinearSuccessorVersion(
                tariffPlanId,
                request.effectiveFrom(),
                request.unitPrice(),
                request.fixedCharge(),
                request.name()));
    }

    public record CreateTariffVersionRequest(
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant effectiveFrom,
            BigDecimal unitPrice,
            BigDecimal fixedCharge,
            @Size(max = 150) String name,
            List<@Valid TariffTierRequest> tiers) {}

    public record CreateTariffPlanRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 100) String code,
            @Size(max = 2000) String description,
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant effectiveFrom,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant effectiveUntil,
            BigDecimal unitPrice,
            BigDecimal fixedCharge,
            @Size(max = 50) String customerClass,
            List<@Valid TariffTierRequest> tiers) {}

    public record TariffTierRequest(
            @NotNull BigDecimal minimumUsage,
            BigDecimal maximumUsage,
            @NotNull BigDecimal unitPrice) {}

    public record TariffPlanResponse(
            UUID id,
            String name,
            String code,
            String status,
            Instant effectiveFrom,
            Instant effectiveUntil,
            String customerClass,
            Instant createdAt) {
        static TariffPlanResponse from(TariffPlanEntity entity) {
            return new TariffPlanResponse(
                    entity.getId(),
                    entity.getName(),
                    entity.getCode(),
                    entity.getStatus(),
                    entity.getEffectiveFrom(),
                    entity.getEffectiveUntil(),
                    entity.getCustomerClass(),
                    entity.getCreatedAt());
        }
    }

    public record TariffRuleResponse(
            UUID id,
            BigDecimal minimumUsage,
            BigDecimal maximumUsage,
            BigDecimal unitPrice,
            BigDecimal fixedCharge,
            String calculationType) {
        static TariffRuleResponse from(TariffRuleEntity entity) {
            return new TariffRuleResponse(
                    entity.getId(),
                    entity.getMinimumUsage(),
                    entity.getMaximumUsage(),
                    entity.getUnitPrice(),
                    entity.getFixedCharge(),
                    entity.getCalculationType());
        }
    }

    public record TariffPlanDetailResponse(TariffPlanResponse plan, List<TariffRuleResponse> rules) {
        static TariffPlanDetailResponse from(TariffPlanManagementService.TariffPlanWithRules data) {
            return new TariffPlanDetailResponse(
                    TariffPlanResponse.from(data.plan()),
                    data.rules().stream().map(TariffRuleResponse::from).toList());
        }
    }

    public record PagedTariffPlanResponse(
            List<TariffPlanResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {
        static PagedTariffPlanResponse from(Page<TariffPlanEntity> page) {
            return new PagedTariffPlanResponse(
                    page.getContent().stream().map(TariffPlanResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}