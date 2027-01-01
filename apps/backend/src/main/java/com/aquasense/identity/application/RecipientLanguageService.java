package com.aquasense.identity.application;

import com.aquasense.identity.api.RecipientLanguageApi;
import com.aquasense.identity.infrastructure.UserEntity;
import com.aquasense.identity.infrastructure.UserRepository;
import com.aquasense.translation.api.MessageCatalogApi;
import com.aquasense.translation.api.TranslationLookupApi;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Locale;
import java.util.UUID;

@Service
public class RecipientLanguageService implements RecipientLanguageApi {

    private final UserRepository userRepository;
    private final UserIdentityService userIdentityService;
    private final TranslationLookupApi translationLookupApi;
    private final MessageCatalogApi messageCatalogApi;

    public RecipientLanguageService(
            UserRepository userRepository,
            UserIdentityService userIdentityService,
            TranslationLookupApi translationLookupApi,
            MessageCatalogApi messageCatalogApi) {
        this.userRepository = userRepository;
        this.userIdentityService = userIdentityService;
        this.translationLookupApi = translationLookupApi;
        this.messageCatalogApi = messageCatalogApi;
    }

    @Override
    @Transactional(readOnly = true)
    public String forSms(String phoneE164, UUID tenantId, boolean preferRequestLanguage) {
        if (phoneE164 != null) {
            String preferred = userRepository
                    .findByPhoneE164(phoneE164)
                    .map(UserEntity::getPreferredLanguage)
                    .orElse(null);
            if (enabled(preferred)) {
                return preferred;
            }
        }
        if (preferRequestLanguage) {
            String requested = requestLanguage();
            if (enabled(requested)) {
                return requested;
            }
        }
        return tenantOrEnglish(tenantId);
    }

    @Override
    @Transactional(readOnly = true)
    public String forCurrentUser(UUID tenantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            try {
                var userId = userIdentityService.resolveUserIdFromAuthentication(authentication);
                if (userId.isPresent()) {
                    String preferred = userIdentityService.getById(userId.get()).getPreferredLanguage();
                    if (enabled(preferred)) {
                        return preferred;
                    }
                }
            } catch (RuntimeException ignored) {
                // Fall through to the request or tenant language.
            }
        }
        String requested = requestLanguage();
        if (enabled(requested)) {
            return requested;
        }
        return tenantOrEnglish(tenantId);
    }

    private String tenantOrEnglish(UUID tenantId) {
        return messageCatalogApi.defaultTenantLanguage(tenantId).orElse("en");
    }

    private boolean enabled(String language) {
        return language != null
                && !language.isBlank()
                && translationLookupApi.isEnabledPlatformLanguage(language);
    }

    static String normalizeLanguage(String language) {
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

    private static String requestLanguage() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        String header = attributes.getRequest().getHeader("Accept-Language");
        if (header == null || header.isBlank()) {
            return null;
        }
        return normalizeLanguage(header);
    }
}
