package com.aquasense.translation.api;

import com.aquasense.translation.application.TranslationManagementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/translations")
public class TranslationAdminController {

    private final TranslationManagementService managementService;

    public TranslationAdminController(TranslationManagementService managementService) {
        this.managementService = managementService;
    }

    @GetMapping("/admin/languages")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    List<TranslationManagementService.AdminLanguageView> adminLanguages() {
        return managementService.adminLanguages();
    }

    @GetMapping("/admin/available-languages")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    List<TranslationManagementService.PlatformLanguageView> availableLanguages() {
        return managementService.availablePlatformLanguages();
    }

    @PostMapping("/admin/languages")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    TranslationManagementService.AdminLanguageView addLanguage(@Valid @RequestBody AddLanguageRequest request) {
        return managementService.addLanguage(request.code(), request.name());
    }

    @PatchMapping("/admin/languages/{code}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    TranslationManagementService.AdminLanguageView setEnabled(
            @PathVariable String code, @Valid @RequestBody LanguageEnabledRequest request) {
        return managementService.setLanguageEnabled(code, request.enabled());
    }

    @GetMapping("/admin/entries")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    TranslationManagementService.EntryPage entries(
            @RequestParam String language,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return managementService.listEntries(language, q, page, size);
    }

    @PutMapping("/admin/entries")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    TranslationManagementService.EntryView saveDraft(@Valid @RequestBody SaveDraftRequest request) {
        return managementService.saveDraft(request.language(), request.key(), request.value());
    }

    @PostMapping("/admin/publish")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    TranslationManagementService.PublishResult publish(@Valid @RequestBody PublishRequest request) {
        return managementService.publish(request.language());
    }

    @GetMapping("/admin/export")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    ResponseEntity<byte[]> export(
            @RequestParam String language, @RequestParam(defaultValue = "json") String format) {
        TranslationManagementService.ExportPayload payload = managementService.export(language, format);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + payload.filename() + "\"")
                .contentType(MediaType.parseMediaType(payload.contentType()))
                .body(payload.body().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping(value = "/admin/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"translation.manage\")")
    TranslationManagementService.ImportResult importFile(
            @RequestParam String language,
            @RequestParam(required = false) String format,
            @RequestParam("file") MultipartFile file)
            throws Exception {
        return managementService.importFile(language, format, file.getBytes());
    }

    public record AddLanguageRequest(
            @NotBlank @Size(max = 16) String code, @Size(max = 80) String name) {
    }

    public record LanguageEnabledRequest(@NotNull Boolean enabled) {
    }

    public record SaveDraftRequest(
            @NotBlank String language, @NotBlank @Size(max = 200) String key, @NotBlank String value) {
    }

    public record PublishRequest(@NotBlank String language) {
    }
}
