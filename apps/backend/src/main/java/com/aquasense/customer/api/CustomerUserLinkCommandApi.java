package com.aquasense.customer.api;

import java.util.UUID;

public interface CustomerUserLinkCommandApi {

    void linkPortalUser(UUID customerId, UUID userId);

    /** Called from verified self-service onboarding (no admin actor in security context). */
    void linkPortalUserSelfService(UUID tenantId, UUID customerId, UUID userId);
}