package com.aquasense.translation.application;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TranslationCatalogCache {

    private final ConcurrentHashMap<String, CachedCatalog> catalogs = new ConcurrentHashMap<>();

    public CachedCatalog get(String key) {
        return catalogs.get(key);
    }

    public void put(String key, CachedCatalog catalog) {
        catalogs.put(key, catalog);
    }

    public record CachedCatalog(String version, String etag, Map<String, String> translations) {
    }
}
