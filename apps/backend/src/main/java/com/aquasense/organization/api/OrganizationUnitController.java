package com.aquasense.organization.api;

import com.aquasense.organization.application.OrganizationUnitService;
import com.aquasense.organization.infrastructure.OrganizationUnitEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organization-units")
public class OrganizationUnitController {

    private final OrganizationUnitService unitService;

    public OrganizationUnitController(OrganizationUnitService unitService) {
        this.unitService = unitService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.read')")
    List<OrganizationUnitResponse> list() {
        return unitService.listUnits().stream().map(OrganizationUnitResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.manage')")
    OrganizationUnitResponse create(@Valid @RequestBody CreateOrganizationUnitRequest request) {
        OrganizationUnitEntity entity = unitService.createUnit(
                request.levelId(),
                request.parentId(),
                request.name(),
                request.code(),
                request.description());
        return OrganizationUnitResponse.from(entity);
    }

    @GetMapping("/{id}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.read')")
    OrganizationUnitResponse get(@PathVariable UUID id) {
        return OrganizationUnitResponse.from(unitService.getUnit(id));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.manage')")
    OrganizationUnitResponse update(
            @PathVariable UUID id, @Valid @RequestBody UpdateOrganizationUnitRequest request) {
        OrganizationUnitEntity entity = unitService.updateUnit(
                id, request.name(), request.description(), request.status());
        return OrganizationUnitResponse.from(entity);
    }

    @GetMapping("/{id}/children")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.read')")
    List<UUID> children(@PathVariable UUID id) {
        return unitService.children(id);
    }

    @GetMapping("/{id}/ancestors")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.read')")
    List<UUID> ancestors(@PathVariable UUID id) {
        return unitService.ancestors(id);
    }

    @GetMapping("/{id}/descendants")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.read')")
    List<UUID> descendants(@PathVariable UUID id) {
        return unitService.descendants(id);
    }

    @PostMapping("/{id}/move")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.manage')")
    OrganizationUnitResponse move(@PathVariable UUID id, @Valid @RequestBody MoveOrganizationUnitRequest request) {
        return OrganizationUnitResponse.from(unitService.moveUnit(id, request.newParentId()));
    }

    public record CreateOrganizationUnitRequest(
            @NotNull UUID levelId,
            UUID parentId,
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 100) String code,
            String description
    ) {
    }

    public record UpdateOrganizationUnitRequest(
            @NotBlank @Size(max = 200) String name,
            String description,
            String status
    ) {
    }

    public record MoveOrganizationUnitRequest(@NotNull UUID newParentId) {
    }

    public record OrganizationUnitResponse(
            UUID id,
            UUID levelId,
            UUID parentId,
            String name,
            String code,
            String status,
            String description) {
        static OrganizationUnitResponse from(OrganizationUnitEntity entity) {
            return new OrganizationUnitResponse(
                    entity.getId(),
                    entity.getLevelId(),
                    entity.getParentId(),
                    entity.getName(),
                    entity.getCode(),
                    entity.getStatus(),
                    entity.getDescription());
        }
    }
}