package com.aquasense.gis.api;

import com.aquasense.gis.application.ServiceBoundaryService;
import com.aquasense.gis.infrastructure.ServiceBoundaryEntity;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gis/service-boundaries")
public class ServiceBoundaryController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ServiceBoundaryService serviceBoundaryService;
    private final OrganizationHierarchyApi organizationHierarchyApi;

    public ServiceBoundaryController(
            ServiceBoundaryService serviceBoundaryService, OrganizationHierarchyApi organizationHierarchyApi) {
        this.serviceBoundaryService = serviceBoundaryService;
        this.organizationHierarchyApi = organizationHierarchyApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.boundary.read\")")
    PagedBoundariesResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID organizationUnitId,
            @RequestParam(required = false) String q) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<ServiceBoundaryEntity> result = serviceBoundaryService.search(
                organizationUnitId, q, PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        Map<UUID, String> unitNames = organizationHierarchyApi.unitNames(
                TenantContext.requireTenantId(),
                result.getContent().stream().map(ServiceBoundaryEntity::getOrganizationUnitId).toList());
        return PagedBoundariesResponse.from(result, unitNames);
    }

    @GetMapping("/{boundaryId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.boundary.read\")")
    BoundaryResponse get(@PathVariable UUID boundaryId) {
        return labeledBoundary(serviceBoundaryService.get(boundaryId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.boundary.manage\")")
    BoundaryResponse create(@Valid @RequestBody CreateBoundaryRequest request) {
        return labeledBoundary(serviceBoundaryService.create(
                request.organizationUnitId(), request.name(), request.boundaryGeojson()));
    }

    public record CreateBoundaryRequest(
            @NotNull UUID organizationUnitId, @NotBlank String name, @NotNull Map<String, Object> boundaryGeojson) {}

    public record BoundaryResponse(
            UUID id,
            UUID organizationUnitId,
            String name,
            Map<String, Object> boundaryGeojson,
            Instant createdAt,
            String organizationUnitName) {
        static BoundaryResponse from(ServiceBoundaryEntity entity, String organizationUnitName) {
            return new BoundaryResponse(
                    entity.getId(),
                    entity.getOrganizationUnitId(),
                    entity.getName(),
                    entity.getBoundaryGeojson(),
                    entity.getCreatedAt(),
                    organizationUnitName);
        }
    }

    public record PagedBoundariesResponse(
            List<BoundaryResponse> content, int page, int size, long totalElements, int totalPages) {
        static PagedBoundariesResponse from(Page<ServiceBoundaryEntity> page, Map<UUID, String> unitNames) {
            return new PagedBoundariesResponse(
                    page.getContent().stream()
                            .map(entity -> BoundaryResponse.from(
                                    entity, unitNames.get(entity.getOrganizationUnitId())))
                            .toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    private BoundaryResponse labeledBoundary(ServiceBoundaryEntity entity) {
        return BoundaryResponse.from(
                entity,
                organizationHierarchyApi
                        .unitNames(TenantContext.requireTenantId(), List.of(entity.getOrganizationUnitId()))
                        .get(entity.getOrganizationUnitId()));
    }
}