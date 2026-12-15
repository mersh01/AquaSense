package com.aquasense.authorization.api;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.authorization.infrastructure.PermissionEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/permissions")
public class PermissionController {

    private final AuthorizationService authorizationService;

    public PermissionController(AuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @GetMapping
    List<PermissionResponse> list() {
        return authorizationService.listPermissionCatalog().stream()
                .map(PermissionResponse::from)
                .toList();
    }

    public record PermissionResponse(UUID id, String code, String module, String action, String description) {
        static PermissionResponse from(PermissionEntity entity) {
            return new PermissionResponse(
                    entity.getId(),
                    entity.getCode(),
                    entity.getModule(),
                    entity.getAction(),
                    entity.getDescription());
        }
    }
}