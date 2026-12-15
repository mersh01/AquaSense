package com.aquasense.organization.api;

import com.aquasense.organization.application.OrganizationLevelService;
import com.aquasense.organization.infrastructure.OrganizationLevelEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organization-levels")
public class OrganizationLevelController {

    private final OrganizationLevelService levelService;

    public OrganizationLevelController(OrganizationLevelService levelService) {
        this.levelService = levelService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.read')")
    List<OrganizationLevelResponse> list() {
        return levelService.listLevels().stream().map(OrganizationLevelResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('organization.manage')")
    OrganizationLevelResponse create(@Valid @RequestBody CreateOrganizationLevelRequest request) {
        OrganizationLevelEntity entity = levelService.createLevel(
                request.name(),
                request.code(),
                request.depth(),
                request.allowedParentLevelIds());
        return OrganizationLevelResponse.from(entity);
    }

    public record CreateOrganizationLevelRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 50) String code,
            @Min(1) int depth,
            List<UUID> allowedParentLevelIds
    ) {
    }

    public record OrganizationLevelResponse(UUID id, String name, String code, int depth) {
        static OrganizationLevelResponse from(OrganizationLevelEntity entity) {
            return new OrganizationLevelResponse(
                    entity.getId(), entity.getName(), entity.getCode(), entity.getDepth());
        }
    }
}