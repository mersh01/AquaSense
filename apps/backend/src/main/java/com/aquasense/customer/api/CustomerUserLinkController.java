package com.aquasense.customer.api;

import com.aquasense.customer.application.CustomerUserLinkManagementService;
import com.aquasense.customer.infrastructure.CustomerUserLinkEntity;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers/{customerId}/user-links")
public class CustomerUserLinkController {

    private final CustomerUserLinkManagementService linkManagementService;

    public CustomerUserLinkController(CustomerUserLinkManagementService linkManagementService) {
        this.linkManagementService = linkManagementService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.update')")
    LinkResponse link(@PathVariable UUID customerId, @RequestBody LinkUserRequest request) {
        return LinkResponse.from(linkManagementService.linkUser(customerId, request.userId()));
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.update')")
    void deactivate(@PathVariable UUID customerId, @PathVariable UUID userId) {
        linkManagementService.deactivate(customerId, userId);
    }

    public record LinkUserRequest(@NotNull UUID userId) {}

    public record LinkResponse(UUID id, UUID userId, UUID customerId, String status, Instant createdAt) {
        static LinkResponse from(CustomerUserLinkEntity entity) {
            return new LinkResponse(
                    entity.getId(), entity.getUserId(), entity.getCustomerId(), entity.getStatus(), entity.getCreatedAt());
        }
    }
}