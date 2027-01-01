package com.aquasense.translation.api;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface MessageCatalogApi {

    String format(UUID tenantId, String language, String key, Map<String, ?> parameters);

    Optional<String> defaultTenantLanguage(UUID tenantId);
}
