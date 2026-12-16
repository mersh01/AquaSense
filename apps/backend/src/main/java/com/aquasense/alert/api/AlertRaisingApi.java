package com.aquasense.alert.api;

import java.util.UUID;

public interface AlertRaisingApi {

    RaisedAlertRef raiseOrDeduplicate(
            UUID organizationUnitId,
            String alertType,
            String severity,
            String dedupeKey,
            String title,
            String description,
            String sourceType,
            UUID sourceId);

    record RaisedAlertRef(UUID id, String status, int occurrenceCount, boolean deduplicated) {}
}
