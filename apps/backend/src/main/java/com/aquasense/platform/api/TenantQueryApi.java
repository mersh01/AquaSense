package com.aquasense.platform.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TenantQueryApi {

    TenantStatus getStatus(UUID tenantId);

    boolean exists(UUID tenantId);

    List<TenantSummary> findSummariesByIds(Collection<UUID> tenantIds);

    List<TenantSummary> listActiveNationalReportingParticipants();

    String getTimezone(UUID tenantId);

    String getCurrencyCode(UUID tenantId);
}