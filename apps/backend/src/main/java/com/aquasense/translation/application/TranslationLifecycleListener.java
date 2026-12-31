package com.aquasense.translation.application;

import com.aquasense.shared.events.TenantCreatedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class TranslationLifecycleListener {

    private final TranslationBootstrapService bootstrapService;

    public TranslationLifecycleListener(TranslationBootstrapService bootstrapService) {
        this.bootstrapService = bootstrapService;
    }

    @EventListener
    public void onTenantCreated(TenantCreatedEvent event) {
        bootstrapService.bootstrapTenant(event.tenantId());
    }
}
