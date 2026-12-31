package com.aquasense.translation.api;

import com.aquasense.translation.application.TranslationCatalogService;
import com.aquasense.translation.application.TranslationLookupService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/translations")
public class TranslationController {

    private final TranslationCatalogService catalogService;

    public TranslationController(TranslationCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/languages")
    List<TranslationCatalogService.LanguageView> languages() {
        return catalogService.tenantLanguages();
    }

    @GetMapping
    ResponseEntity<PublishedTranslationsResponse> published(
            @RequestParam(required = false) String language,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        String requested = language == null || language.isBlank() ? acceptLanguage : language;
        TranslationLookupService.CatalogSnapshot catalog = catalogService.tenantCatalog(requested);
        if (catalog.etag().equals(ifNoneMatch)) {
            return ResponseEntity.status(304)
                    .eTag(catalog.etag())
                    .cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePrivate())
                    .build();
        }
        return ResponseEntity.ok()
                .eTag(catalog.etag())
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePrivate())
                .body(new PublishedTranslationsResponse(
                        TranslationLookupService.normalizeLanguage(requested),
                        catalog.version(),
                        catalog.translations()));
    }

    public record PublishedTranslationsResponse(String language, String version, Map<String, String> translations) {
    }
}
