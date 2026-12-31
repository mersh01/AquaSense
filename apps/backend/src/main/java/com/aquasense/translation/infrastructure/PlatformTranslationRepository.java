package com.aquasense.translation.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlatformTranslationRepository extends JpaRepository<PlatformTranslationEntity, UUID> {

    List<PlatformTranslationEntity> findByLanguageCodeAndStatus(String languageCode, String status);

    Optional<PlatformTranslationEntity> findByLanguageCodeAndTranslationKeyAndStatus(
            String languageCode, String translationKey, String status);
}
