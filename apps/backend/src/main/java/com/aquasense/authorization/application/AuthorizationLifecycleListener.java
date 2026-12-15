package com.aquasense.authorization.application;

import com.aquasense.shared.events.TenantCreatedEvent;
import com.aquasense.shared.events.TenantMembershipGrantedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class AuthorizationLifecycleListener {

    private final AuthorizationService authorizationService;

    public AuthorizationLifecycleListener(AuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @EventListener
    public void onTenantCreated(TenantCreatedEvent event) {
        authorizationService.bootstrapTenantRoles(event.tenantId());
    }

    @EventListener
    public void onMembershipGranted(TenantMembershipGrantedEvent event) {
        if (event.initialRoleCode() != null && !event.initialRoleCode().isBlank()) {
            authorizationService.assignInitialRoleByCode(event.tenantId(), event.userId(), event.initialRoleCode());
        } else {
            authorizationService.assignDefaultMemberRole(event.tenantId(), event.userId());
        }
    }
}