package com.aquasense.translation.application;

import com.aquasense.translation.api.MessageCatalogApi;
import com.aquasense.translation.api.TranslationLookupApi;
import com.aquasense.translation.infrastructure.TenantLanguageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MessageCatalogService implements MessageCatalogApi {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z0-9_]+)\\}");

    private final TranslationLookupApi translationLookupApi;
    private final TenantLanguageRepository tenantLanguageRepository;

    public MessageCatalogService(
            TranslationLookupApi translationLookupApi, TenantLanguageRepository tenantLanguageRepository) {
        this.translationLookupApi = translationLookupApi;
        this.tenantLanguageRepository = tenantLanguageRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public String format(UUID tenantId, String language, String key, Map<String, ?> parameters) {
        String template = translationLookupApi
                .lookup(tenantId, language, key)
                .or(() -> translationLookupApi.lookup(tenantId, TranslationLookupService.ENGLISH, key))
                .orElse(key);
        return interpolate(template, parameters);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> defaultTenantLanguage(UUID tenantId) {
        if (tenantId == null) {
            return Optional.empty();
        }
        return tenantLanguageRepository
                .findByTenantIdAndDefaultLanguageTrue(tenantId)
                .filter(language -> language.isEnabled())
                .map(language -> language.getCode());
    }

    public static String interpolate(String template, Map<String, ?> parameters) {
        if (template == null || parameters == null || parameters.isEmpty()) {
            return template;
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder rendered = new StringBuilder();
        while (matcher.find()) {
            Object value = parameters.get(matcher.group(1));
            matcher.appendReplacement(
                    rendered, Matcher.quoteReplacement(value == null ? matcher.group(0) : String.valueOf(value)));
        }
        matcher.appendTail(rendered);
        return rendered.toString();
    }
}
