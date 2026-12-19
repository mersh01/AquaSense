package com.aquasense.maintenance.api;

import java.time.Instant;
import java.util.UUID;

public interface WorkReviewApi {
    Snapshot lock(UUID orderId);
    void complete(UUID orderId);

    record Snapshot(UUID assignee, UUID organizationUnitId, UUID serviceConnectionId, String issueType,
                    String status, String requestStatus, Instant revision) {}
}
