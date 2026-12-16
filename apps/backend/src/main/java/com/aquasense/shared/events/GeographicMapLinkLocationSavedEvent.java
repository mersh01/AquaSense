package com.aquasense.shared.events;

import java.util.UUID;

/** Published after a map-linkable business record stores coordinates (FR-GIS-002 auto-sync). */
public record GeographicMapLinkLocationSavedEvent(UUID tenantId, LinkType linkType, UUID linkId) {

    public enum LinkType {
        DEVICE,
        WORK_ORDER,
        SERVICE_CONNECTION
    }
}