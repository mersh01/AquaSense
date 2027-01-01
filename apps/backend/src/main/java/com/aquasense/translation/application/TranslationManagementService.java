package com.aquasense.translation.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.translation.application.TranslationExceptions.InvalidTranslationImportException;
import com.aquasense.translation.application.TranslationExceptions.InvalidTranslationLanguageException;
import com.aquasense.translation.application.TranslationExceptions.TranslationLanguageConflictException;
import com.aquasense.translation.infrastructure.PlatformLanguageEntity;
import com.aquasense.translation.infrastructure.PlatformLanguageRepository;
import com.aquasense.translation.infrastructure.PlatformTranslationEntity;
import com.aquasense.translation.infrastructure.PlatformTranslationRepository;
import com.aquasense.translation.infrastructure.TenantLanguageEntity;
import com.aquasense.translation.infrastructure.TenantLanguageRepository;
import com.aquasense.translation.infrastructure.TranslationEntity;
import com.aquasense.translation.infrastructure.TranslationRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TranslationManagementService {

    public static final String DRAFT = "DRAFT";

    private final TenantLanguageRepository tenantLanguageRepository;
    private final TranslationRepository translationRepository;
    private final PlatformLanguageRepository platformLanguageRepository;
    private final PlatformTranslationRepository platformTranslationRepository;
    private final TranslationAccessContext accessContext;
    private final AuditRecordingApi auditRecordingApi;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public TranslationManagementService(
            TenantLanguageRepository tenantLanguageRepository,
            TranslationRepository translationRepository,
            PlatformLanguageRepository platformLanguageRepository,
            PlatformTranslationRepository platformTranslationRepository,
            TranslationAccessContext accessContext,
            AuditRecordingApi auditRecordingApi,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.tenantLanguageRepository = tenantLanguageRepository;
        this.translationRepository = translationRepository;
        this.platformLanguageRepository = platformLanguageRepository;
        this.platformTranslationRepository = platformTranslationRepository;
        this.accessContext = accessContext;
        this.auditRecordingApi = auditRecordingApi;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<AdminLanguageView> adminLanguages() {
        UUID tenantId = TenantContext.requireTenantId();
        Map<String, String> english = englishSources();
        return tenantLanguageRepository.findByTenantIdOrderByCodeAsc(tenantId).stream()
                .map(language -> toAdminLanguage(tenantId, language, english))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PlatformLanguageView> availablePlatformLanguages() {
        UUID tenantId = TenantContext.requireTenantId();
        Set<String> existing = tenantLanguageRepository.findByTenantIdOrderByCodeAsc(tenantId).stream()
                .map(TenantLanguageEntity::getCode)
                .collect(Collectors.toSet());
        return platformLanguageRepository.findByEnabledTrueOrderByCodeAsc().stream()
                .filter(language -> !existing.contains(language.getCode()))
                .map(language -> new PlatformLanguageView(language.getCode(), language.getName()))
                .toList();
    }

    @Transactional
    public AdminLanguageView addLanguage(String code, String name) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalized = TranslationValueRules.requireLanguageCode(code);
        String resolvedName = resolveLanguageName(normalized, name);
        TenantLanguageEntity existing = tenantLanguageRepository
                .findByTenantIdAndCode(tenantId, normalized)
                .orElse(null);
        if (existing != null) {
            if (existing.isEnabled()) {
                throw new TranslationLanguageConflictException("Language is already enabled: " + normalized);
            }
            existing.setEnabled(true);
            existing.setName(resolvedName);
            tenantLanguageRepository.save(existing);
            ensureVersionRow(tenantId, normalized);
            audit(tenantId, "TRANSLATION_LANGUAGE_ENABLED", existing.getId(), Map.of("code", normalized));
            return toAdminLanguage(tenantId, existing, englishSources());
        }
        TenantLanguageEntity created = new TenantLanguageEntity();
        created.setTenantId(tenantId);
        created.setCode(normalized);
        created.setName(resolvedName);
        created.setEnabled(true);
        created.setDefaultLanguage(false);
        tenantLanguageRepository.saveAndFlush(created);
        ensureVersionRow(tenantId, normalized);
        audit(tenantId, "TRANSLATION_LANGUAGE_ADDED", created.getId(), Map.of("code", normalized));
        return toAdminLanguage(tenantId, created, englishSources());
    }

    @Transactional
    public AdminLanguageView setLanguageEnabled(String code, boolean enabled) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalized = TranslationValueRules.requireLanguageCode(code);
        TenantLanguageEntity language = tenantLanguageRepository
                .findByTenantIdAndCode(tenantId, normalized)
                .orElseThrow(() -> new InvalidTranslationLanguageException(normalized));
        if (!enabled && language.isDefaultLanguage()) {
            throw new TranslationLanguageConflictException("The default language cannot be disabled");
        }
        language.setEnabled(enabled);
        tenantLanguageRepository.save(language);
        audit(
                tenantId,
                enabled ? "TRANSLATION_LANGUAGE_ENABLED" : "TRANSLATION_LANGUAGE_DISABLED",
                language.getId(),
                Map.of("code", normalized, "enabled", enabled));
        return toAdminLanguage(tenantId, language, englishSources());
    }

    @Transactional(readOnly = true)
    public EntryPage listEntries(String language, String query, int page, int size) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalized = requireTenantLanguage(tenantId, language);
        Map<String, String> english = englishSources();
        Map<String, TranslationEntity> tenantRows = tenantRows(tenantId, normalized);
        Map<String, String> platformRows = platformValues(normalized);
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<EntryView> matched = new ArrayList<>();
        for (Map.Entry<String, String> source : english.entrySet()) {
            TranslationEntity tenant = tenantRows.get(source.getKey());
            String tenantValue = tenant == null ? null : tenant.getValue();
            String platformValue = platformRows.get(source.getKey());
            String haystack = (source.getKey() + " " + source.getValue() + " "
                    + (tenantValue == null ? "" : tenantValue) + " "
                    + (platformValue == null ? "" : platformValue)).toLowerCase(Locale.ROOT);
            if (!needle.isEmpty() && !haystack.contains(needle)) {
                continue;
            }
            matched.add(new EntryView(
                    source.getKey(),
                    source.getValue(),
                    platformValue,
                    tenantValue,
                    tenant == null ? null : tenant.getStatus(),
                    TranslationValueRules.placeholders(source.getValue())));
        }
        int safeSize = Math.min(Math.max(size, 1), 50);
        int safePage = Math.max(page, 0);
        int from = Math.min(safePage * safeSize, matched.size());
        int to = Math.min(from + safeSize, matched.size());
        return new EntryPage(matched.subList(from, to), safePage, safeSize, matched.size());
    }

    @Transactional
    public EntryView saveDraft(String language, String key, String value) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalized = requireTenantLanguage(tenantId, language);
        Map<String, String> english = englishSources();
        String knownKey = TranslationValueRules.requireKnownKey(key, english.keySet());
        String plain = TranslationValueRules.requirePlainText(value);
        TranslationValueRules.requireMatchingPlaceholders(english.get(knownKey), plain);
        TranslationEntity entity = translationRepository
                .findByTenantIdAndLanguageCodeAndTranslationKey(tenantId, normalized, knownKey)
                .orElseGet(TranslationEntity::new);
        entity.setTenantId(tenantId);
        entity.setLanguageCode(normalized);
        entity.setTranslationKey(knownKey);
        entity.setValue(plain);
        entity.setStatus(DRAFT);
        translationRepository.save(entity);
        audit(tenantId, "TRANSLATION_DRAFT_SAVED", null, Map.of("language", normalized, "key", knownKey));
        return new EntryView(
                knownKey,
                english.get(knownKey),
                platformValues(normalized).get(knownKey),
                plain,
                DRAFT,
                TranslationValueRules.placeholders(english.get(knownKey)));
    }

    @Transactional
    public PublishResult publish(String language) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalized = requireTenantLanguage(tenantId, language);
        List<TranslationEntity> drafts = translationRepository.findByTenantIdAndLanguageCode(tenantId, normalized)
                .stream()
                .filter(row -> DRAFT.equals(row.getStatus()))
                .toList();
        for (TranslationEntity draft : drafts) {
            draft.setStatus(TranslationLookupService.PUBLISHED);
            translationRepository.save(draft);
        }
        bumpVersion(tenantId, normalized);
        audit(tenantId, "TRANSLATION_PUBLISHED", null, Map.of("language", normalized, "count", drafts.size()));
        return new PublishResult(normalized, drafts.size());
    }

    @Transactional(readOnly = true)
    public ExportPayload export(String language, String format) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalized = requireTenantLanguage(tenantId, language);
        Map<String, String> english = englishSources();
        Map<String, TranslationEntity> tenantRows = tenantRows(tenantId, normalized);
        Map<String, String> platformRows = platformValues(normalized);
        Map<String, String> exported = new LinkedHashMap<>();
        for (String key : english.keySet()) {
            TranslationEntity tenant = tenantRows.get(key);
            if (tenant != null) {
                exported.put(key, tenant.getValue());
            } else if (platformRows.containsKey(key)) {
                exported.put(key, platformRows.get(key));
            } else {
                exported.put(key, "");
            }
        }
        String resolvedFormat = format == null ? "json" : format.trim().toLowerCase(Locale.ROOT);
        if ("csv".equals(resolvedFormat)) {
            return new ExportPayload("text/csv; charset=UTF-8", "translations-" + normalized + ".csv", toCsv(exported));
        }
        if ("json".equals(resolvedFormat)) {
            try {
                String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(exported);
                return new ExportPayload(
                        "application/json; charset=UTF-8", "translations-" + normalized + ".json", json);
            } catch (Exception ex) {
                throw new InvalidTranslationImportException("Unable to export translations");
            }
        }
        throw new InvalidTranslationImportException("Export format must be csv or json");
    }

    @Transactional
    public ImportResult importFile(String language, String format, byte[] bytes) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalized = requireTenantLanguage(tenantId, language);
        if (bytes == null || bytes.length == 0) {
            throw new InvalidTranslationImportException("Import file is empty");
        }
        String text = new String(stripBom(bytes), StandardCharsets.UTF_8);
        Map<String, String> incoming = parseImport(format, text);
        int imported = 0;
        for (Map.Entry<String, String> entry : incoming.entrySet()) {
            saveDraft(normalized, entry.getKey(), entry.getValue());
            imported++;
        }
        audit(tenantId, "TRANSLATION_IMPORTED", null, Map.of("language", normalized, "count", imported));
        return new ImportResult(normalized, imported, englishSources().size());
    }

    private Map<String, String> parseImport(String format, String text) {
        String resolved = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
        if (resolved.isBlank()) {
            resolved = text.stripLeading().startsWith("{") || text.stripLeading().startsWith("[") ? "json" : "csv";
        }
        try {
            if ("json".equals(resolved)) {
                return parseJson(text);
            }
            if ("csv".equals(resolved)) {
                return parseCsv(text);
            }
        } catch (InvalidTranslationImportException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new InvalidTranslationImportException("Unable to parse translation import");
        }
        throw new InvalidTranslationImportException("Import format must be csv or json");
    }

    private Map<String, String> parseJson(String text) throws Exception {
        JsonNode root = objectMapper.readTree(text);
        Map<String, String> values = new LinkedHashMap<>();
        if (root.isObject() && root.has("translations") && root.get("translations").isObject()) {
            root = root.get("translations");
        }
        if (root.isObject()) {
            root.fields().forEachRemaining(field -> values.put(field.getKey(), field.getValue().asText()));
            return values;
        }
        if (root.isArray()) {
            List<Map<String, String>> rows = objectMapper.convertValue(root, new TypeReference<>() {});
            for (Map<String, String> row : rows) {
                String key = row.getOrDefault("key", row.get("translationKey"));
                values.put(key, row.get("value"));
            }
            return values;
        }
        throw new InvalidTranslationImportException("JSON import must be an object or array of key/value rows");
    }

    private Map<String, String> parseCsv(String text) {
        List<List<String>> rows = readCsv(text);
        if (rows.isEmpty()) {
            throw new InvalidTranslationImportException("CSV import is empty");
        }
        List<String> header = rows.get(0).stream().map(value -> value.trim().toLowerCase(Locale.ROOT)).toList();
        int keyIndex = indexOf(header, "key", "translation_key", "translationkey");
        int valueIndex = indexOf(header, "value");
        int start = 0;
        if (keyIndex >= 0 && valueIndex >= 0) {
            start = 1;
        } else {
            keyIndex = 0;
            valueIndex = 1;
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = start; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (row.size() <= Math.max(keyIndex, valueIndex)) {
                continue;
            }
            String key = row.get(keyIndex).trim();
            if (!key.isEmpty()) {
                values.put(key, row.get(valueIndex));
            }
        }
        return values;
    }

    private static List<List<String>> readCsv(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                current.add(field.toString());
                field.setLength(0);
            } else if (ch == '\n') {
                current.add(field.toString());
                field.setLength(0);
                rows.add(current);
                current = new ArrayList<>();
            } else if (ch != '\r') {
                field.append(ch);
            }
        }
        if (!field.isEmpty() || !current.isEmpty()) {
            current.add(field.toString());
            rows.add(current);
        }
        return rows;
    }

    private static String toCsv(Map<String, String> values) {
        StringBuilder csv = new StringBuilder("key,value\n");
        for (Map.Entry<String, String> entry : values.entrySet()) {
            csv.append(escapeCsv(entry.getKey())).append(',').append(escapeCsv(entry.getValue())).append('\n');
        }
        return csv.toString();
    }

    private static String escapeCsv(String value) {
        String safe = value == null ? "" : value;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n")) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

    private static byte[] stripBom(byte[] bytes) {
        if (bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF) {
            byte[] stripped = new byte[bytes.length - 3];
            System.arraycopy(bytes, 3, stripped, 0, stripped.length);
            return stripped;
        }
        return bytes;
    }

    private static int indexOf(List<String> header, String... names) {
        for (String name : names) {
            int index = header.indexOf(name);
            if (index >= 0) {
                return index;
            }
        }
        return -1;
    }

    private AdminLanguageView toAdminLanguage(UUID tenantId, TenantLanguageEntity language, Map<String, String> english) {
        Map<String, TranslationEntity> tenantRows = tenantRows(tenantId, language.getCode());
        Map<String, String> platformRows = platformValues(language.getCode());
        int total = english.size();
        int translated = 0;
        int published = 0;
        for (String key : english.keySet()) {
            TranslationEntity tenant = tenantRows.get(key);
            boolean hasTenant = tenant != null && tenant.getValue() != null && !tenant.getValue().isBlank();
            boolean hasPlatform = platformRows.containsKey(key);
            if (hasTenant || hasPlatform || TranslationLookupService.ENGLISH.equals(language.getCode())) {
                translated++;
            }
            if ((tenant != null && TranslationLookupService.PUBLISHED.equals(tenant.getStatus()))
                    || hasPlatform
                    || TranslationLookupService.ENGLISH.equals(language.getCode())) {
                published++;
            }
        }
        int completion = total == 0 ? 100 : (int) Math.round(published * 100.0 / total);
        return new AdminLanguageView(
                language.getCode(),
                language.getName(),
                language.isEnabled(),
                language.isDefaultLanguage(),
                completion,
                translated,
                published,
                total);
    }

    private String requireTenantLanguage(UUID tenantId, String language) {
        String normalized = TranslationValueRules.requireLanguageCode(language);
        tenantLanguageRepository
                .findByTenantIdAndCode(tenantId, normalized)
                .orElseThrow(() -> new InvalidTranslationLanguageException(normalized));
        return normalized;
    }

    private String resolveLanguageName(String code, String name) {
        if (name != null && !name.isBlank()) {
            return name.trim();
        }
        return platformLanguageRepository
                .findById(code)
                .map(PlatformLanguageEntity::getName)
                .orElseThrow(() -> new InvalidTranslationLanguageException(code));
    }

    private Map<String, String> englishSources() {
        Map<String, String> english = new LinkedHashMap<>();
        for (PlatformTranslationEntity row :
                platformTranslationRepository.findByLanguageCodeAndStatus(
                        TranslationLookupService.ENGLISH, TranslationLookupService.PUBLISHED)) {
            english.put(row.getTranslationKey(), row.getValue());
        }
        return english;
    }

    private Map<String, String> platformValues(String language) {
        Map<String, String> values = new LinkedHashMap<>();
        for (PlatformTranslationEntity row :
                platformTranslationRepository.findByLanguageCodeAndStatus(language, TranslationLookupService.PUBLISHED)) {
            values.put(row.getTranslationKey(), row.getValue());
        }
        return values;
    }

    private Map<String, TranslationEntity> tenantRows(UUID tenantId, String language) {
        Map<String, TranslationEntity> rows = new LinkedHashMap<>();
        for (TranslationEntity row : translationRepository.findByTenantIdAndLanguageCode(tenantId, language)) {
            rows.put(row.getTranslationKey(), row);
        }
        return rows;
    }

    private void ensureVersionRow(UUID tenantId, String language) {
        jdbcTemplate.update(
                """
                INSERT INTO tenant_translation_versions (tenant_id, language_code, version)
                VALUES (?, ?, 1)
                ON CONFLICT (tenant_id, language_code) DO NOTHING
                """,
                tenantId,
                language);
    }

    private void bumpVersion(UUID tenantId, String language) {
        jdbcTemplate.update(
                """
                UPDATE tenant_translation_versions
                SET version = version + 1, updated_at = NOW()
                WHERE tenant_id = ? AND language_code = ?
                """,
                tenantId,
                language);
    }

    private void audit(UUID tenantId, String action, UUID resourceId, Map<String, Object> values) {
        auditRecordingApi.recordTenantAction(
                tenantId, accessContext.requireUserId(tenantId), action, "TRANSLATION", resourceId, Map.of(), values);
    }

    public record AdminLanguageView(
            String code,
            String name,
            boolean enabled,
            boolean defaultLanguage,
            int completionPercent,
            int translatedKeys,
            int publishedKeys,
            int totalKeys) {
    }

    public record PlatformLanguageView(String code, String name) {
    }

    public record EntryView(
            String key,
            String english,
            String platformValue,
            String tenantValue,
            String status,
            Set<String> placeholders) {
    }

    public record EntryPage(List<EntryView> content, int page, int size, int totalElements) {
    }

    public record PublishResult(String language, int publishedCount) {
    }

    public record ImportResult(String language, int importedCount, int totalKeys) {
    }

    public record ExportPayload(String contentType, String filename, String body) {
    }
}
