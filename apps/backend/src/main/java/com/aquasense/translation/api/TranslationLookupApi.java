package com.aquasense.translation.api;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface TranslationLookupApi {

    Optional<String> lookup(UUID tenantId, String language, String key);

    Map<String, String> publishedCatalog(UUID tenantId, String language);
}
