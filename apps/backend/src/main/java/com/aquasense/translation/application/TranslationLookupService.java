package com.aquasense.translation.application;

import com.aquasense.translation.api.TranslationLookupApi;
import com.aquasense.translation.infrastructure.PlatformLanguageRepository;
import com.aquasense.translation.infrastructure.PlatformTranslationEntity;
import com.aquasense.translation.infrastructure.PlatformTranslationRepository;
import com.aquasense.translation.infrastructure.TranslationEntity;
import com.aquasense.translation.infrastructure.TranslationRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class TranslationLookupService implements TranslationLookupApi {

    public static final String ENGLISH = "en";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String PUBLIC_PREFIX = "public.";

    private final TranslationRepository translationRepository;
    private final PlatformTranslationRepository platformTranslationRepository;
    private final PlatformLanguageRepository platformLanguageRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TranslationCatalogCache cache;

    public TranslationLookupService(
            TranslationRepository translationRepository,
            PlatformTranslationRepository platformTranslationRepository,
            PlatformLanguageRepository platformLanguageRepository,
            JdbcTemplate jdbcTemplate,
            TranslationCatalogCache cache) {
        this.translationRepository = translationRepository;
        this.platformTranslationRepository = platformTranslationRepository;
        this.platformLanguageRepository = platformLanguageRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.cache = cache;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> lookup(UUID tenantId, String language, String key) {
        String normalized = normalizeLanguage(language);
        Optional<String> tenantValue = tenantPublished(tenantId, normalized, key);
        if (tenantValue.isPresent()) {
            return tenantValue;
        }
        Optional<String> platformValue = platformPublished(normalized, key);
        if (platformValue.isPresent()) {
            return platformValue;
        }
        if (!ENGLISH.equals(normalized)) {
            Optional<String> tenantEnglish = tenantPublished(tenantId, ENGLISH, key);
            if (tenantEnglish.isPresent()) {
                return tenantEnglish;
            }
            return platformPublished(ENGLISH, key);
        }
        return Optional.empty();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> publishedCatalog(UUID tenantId, String language) {
        return publishedCatalog(tenantId, language, false).translations();
    }

    @Transactional(readOnly = true)
    public CatalogSnapshot publishedCatalog(UUID tenantId, String language, boolean publicOnly) {
        String normalized = normalizeLanguage(language);
        long platformVersion = platformVersion(normalized);
        long englishPlatformVersion = platformVersion(ENGLISH);
        long tenantVersion = tenantId == null ? 0 : tenantVersion(tenantId, normalized);
        long englishTenantVersion = tenantId == null || ENGLISH.equals(normalized)
                ? tenantVersion
                : tenantVersion(tenantId, ENGLISH);
        String version = platformVersion + "." + englishPlatformVersion + "." + tenantVersion + "." + englishTenantVersion;
        String cacheKey = (tenantId == null ? "public" : tenantId) + "|" + normalized + "|" + publicOnly + "|" + version;
        TranslationCatalogCache.CachedCatalog cached = cache.get(cacheKey);
        if (cached != null) {
            return new CatalogSnapshot(cached.version(), cached.etag(), cached.translations());
        }
        Map<String, String> resolved = resolveCatalog(tenantId, normalized, publicOnly);
        String etag = "\"" + version + "\"";
        cache.put(cacheKey, new TranslationCatalogCache.CachedCatalog(version, etag, Map.copyOf(resolved)));
        return new CatalogSnapshot(version, etag, resolved);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEnabledPlatformLanguage(String language) {
        String normalized = normalizeLanguage(language);
        return platformLanguageRepository.findById(normalized)
                .filter(languageEntity -> languageEntity.isEnabled())
                .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlatformLanguageView> enabledPlatformLanguages() {
        return platformLanguageRepository.findByEnabledTrueOrderByCodeAsc().stream()
                .map(language -> new PlatformLanguageView(language.getCode(), language.getName()))
                .toList();
    }

    public static String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return ENGLISH;
        }
        String normalized = language.trim().toLowerCase(Locale.ROOT);
        int comma = normalized.indexOf(',');
        if (comma >= 0) {
            normalized = normalized.substring(0, comma);
        }
        int semicolon = normalized.indexOf(';');
        if (semicolon >= 0) {
            normalized = normalized.substring(0, semicolon);
        }
        if (normalized.length() > 2 && normalized.charAt(2) == '-') {
            normalized = normalized.substring(0, 2);
        }
        return normalized;
    }

    private Map<String, String> resolveCatalog(UUID tenantId, String language, boolean publicOnly) {
        Set<String> keys = new LinkedHashSet<>();
        collectKeys(keys, platformTranslationRepository.findByLanguageCodeAndStatus(language, PUBLISHED), publicOnly);
        collectKeys(keys, platformTranslationRepository.findByLanguageCodeAndStatus(ENGLISH, PUBLISHED), publicOnly);
        if (tenantId != null) {
            collectTenantKeys(keys, translationRepository.findByTenantIdAndLanguageCodeAndStatus(
                    tenantId, language, PUBLISHED), publicOnly);
            if (!ENGLISH.equals(language)) {
                collectTenantKeys(keys, translationRepository.findByTenantIdAndLanguageCodeAndStatus(
                        tenantId, ENGLISH, PUBLISHED), publicOnly);
            }
        }
        Map<String, String> resolved = new LinkedHashMap<>();
        for (String key : keys) {
            lookup(tenantId, language, key).ifPresent(value -> resolved.put(key, value));
        }
        return resolved;
    }

    private Optional<String> tenantPublished(UUID tenantId, String language, String key) {
        if (tenantId == null) {
            return Optional.empty();
        }
        return translationRepository
                .findByTenantIdAndLanguageCodeAndTranslationKeyAndStatus(tenantId, language, key, PUBLISHED)
                .map(TranslationEntity::getValue);
    }

    private Optional<String> platformPublished(String language, String key) {
        return platformTranslationRepository
                .findByLanguageCodeAndTranslationKeyAndStatus(language, key, PUBLISHED)
                .map(PlatformTranslationEntity::getValue);
    }

    private long platformVersion(String language) {
        Long version = jdbcTemplate.query(
                "SELECT version FROM platform_translation_versions WHERE language_code = ?",
                rs -> rs.next() ? rs.getLong(1) : 0L,
                language);
        return version == null ? 0L : version;
    }

    private long tenantVersion(UUID tenantId, String language) {
        Long version = jdbcTemplate.query(
                "SELECT version FROM tenant_translation_versions WHERE tenant_id = ? AND language_code = ?",
                rs -> rs.next() ? rs.getLong(1) : 0L,
                tenantId,
                language);
        return version == null ? 0L : version;
    }

    private static void collectKeys(
            Set<String> keys, Iterable<PlatformTranslationEntity> rows, boolean publicOnly) {
        for (PlatformTranslationEntity row : rows) {
            if (!publicOnly || row.getTranslationKey().startsWith(PUBLIC_PREFIX)) {
                keys.add(row.getTranslationKey());
            }
        }
    }

    private static void collectTenantKeys(
            Set<String> keys, Iterable<TranslationEntity> rows, boolean publicOnly) {
        for (TranslationEntity row : rows) {
            if (!publicOnly || row.getTranslationKey().startsWith(PUBLIC_PREFIX)) {
                keys.add(row.getTranslationKey());
            }
        }
    }

    public record CatalogSnapshot(String version, String etag, Map<String, String> translations) {
    }
}
