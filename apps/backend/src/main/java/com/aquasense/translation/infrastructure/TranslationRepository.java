package com.aquasense.translation.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TranslationRepository extends JpaRepository<TranslationEntity, UUID> {

    List<TranslationEntity> findByTenantIdAndLanguageCodeAndStatus(
            UUID tenantId, String languageCode, String status);

    Optional<TranslationEntity> findByTenantIdAndLanguageCodeAndTranslationKeyAndStatus(
            UUID tenantId, String languageCode, String translationKey, String status);

    List<TranslationEntity> findByTenantIdAndLanguageCode(UUID tenantId, String languageCode);

    Optional<TranslationEntity> findByTenantIdAndLanguageCodeAndTranslationKey(
            UUID tenantId, String languageCode, String translationKey);
}
