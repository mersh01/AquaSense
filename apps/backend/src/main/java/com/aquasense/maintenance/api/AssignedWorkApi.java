package com.aquasense.maintenance.api;

import java.time.Instant;
import java.util.UUID;

/** Fieldwork must validate, apply its specialized changes and complete in one transaction. */
public interface AssignedWorkApi {

    /** Locks the caller's in-progress assignment. Null skips only the timestamp check. */
    Task requireAssigned(UUID workOrderId, Instant expectedUpdatedAt);

    void completeAssigned(UUID workOrderId, String notes);

    record Task(UUID id, UUID serviceConnectionId, UUID organizationUnitId, UUID assignedTo,
                String issueType, Instant updatedAt) {}
}
