package com.aquasense.translation.application;

import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.translation.application.TranslationExceptions.DisabledTranslationLanguageException;
import com.aquasense.translation.application.TranslationExceptions.InvalidTranslationLanguageException;
import com.aquasense.translation.infrastructure.PlatformLanguageEntity;
import com.aquasense.translation.infrastructure.PlatformLanguageRepository;
import com.aquasense.translation.infrastructure.TenantLanguageEntity;
import com.aquasense.translation.infrastructure.TenantLanguageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class TranslationCatalogService {

    private final TenantLanguageRepository tenantLanguageRepository;
    private final PlatformLanguageRepository platformLanguageRepository;
    private final TranslationLookupService lookupService;

    public TranslationCatalogService(
            TenantLanguageRepository tenantLanguageRepository,
            PlatformLanguageRepository platformLanguageRepository,
            TranslationLookupService lookupService) {
        this.tenantLanguageRepository = tenantLanguageRepository;
        this.platformLanguageRepository = platformLanguageRepository;
        this.lookupService = lookupService;
    }

    @Transactional(readOnly = true)
    public List<LanguageView> tenantLanguages() {
        UUID tenantId = TenantContext.requireTenantId();
        return tenantLanguageRepository.findByTenantIdOrderByCodeAsc(tenantId).stream()
                .map(language -> new LanguageView(
                        language.getCode(), language.getName(), language.isEnabled(), language.isDefaultLanguage()))
                .toList();
    }

    @Transactional(readOnly = true)
    public TranslationLookupService.CatalogSnapshot tenantCatalog(String language) {
        UUID tenantId = TenantContext.requireTenantId();
        String resolved = resolveTenantLanguage(tenantId, language);
        return lookupService.publishedCatalog(tenantId, resolved, false);
    }

    @Transactional(readOnly = true)
    public TranslationLookupService.CatalogSnapshot publicCatalog(String language) {
        String resolved = TranslationLookupService.normalizeLanguage(language);
        PlatformLanguageEntity platformLanguage = platformLanguageRepository
                .findById(resolved)
                .orElseThrow(() -> new InvalidTranslationLanguageException(resolved));
        if (!platformLanguage.isEnabled()) {
            throw new DisabledTranslationLanguageException(resolved);
        }
        return lookupService.publishedCatalog(null, resolved, true);
    }

    private String resolveTenantLanguage(UUID tenantId, String language) {
        String requested = language == null || language.isBlank()
                ? tenantLanguageRepository
                        .findByTenantIdAndDefaultLanguageTrue(tenantId)
                        .map(TenantLanguageEntity::getCode)
                        .orElse(TranslationLookupService.ENGLISH)
                : TranslationLookupService.normalizeLanguage(language);
        TenantLanguageEntity tenantLanguage = tenantLanguageRepository
                .findByTenantIdAndCode(tenantId, requested)
                .orElseThrow(() -> new InvalidTranslationLanguageException(requested));
        if (!tenantLanguage.isEnabled()) {
            throw new DisabledTranslationLanguageException(requested);
        }
        return requested;
    }

    public record LanguageView(String code, String name, boolean enabled, boolean defaultLanguage) {
    }
}
