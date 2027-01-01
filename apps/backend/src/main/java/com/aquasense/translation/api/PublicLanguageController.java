package com.aquasense.translation.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/public/languages")
public class PublicLanguageController {

    private final TranslationLookupApi translationLookupApi;

    public PublicLanguageController(TranslationLookupApi translationLookupApi) {
        this.translationLookupApi = translationLookupApi;
    }

    @GetMapping
    List<TranslationLookupApi.PlatformLanguageView> languages() {
        return translationLookupApi.enabledPlatformLanguages();
    }
}
