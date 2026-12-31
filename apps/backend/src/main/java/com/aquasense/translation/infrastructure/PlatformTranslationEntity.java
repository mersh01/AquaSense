package com.aquasense.translation.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "platform_translations")
public class PlatformTranslationEntity {

    @Id
    private UUID id;

    @Column(name = "language_code", nullable = false, length = 16)
    private String languageCode;

    @Column(name = "translation_key", nullable = false, length = 200)
    private String translationKey;

    @Column(nullable = false)
    private String value;

    @Column(nullable = false, length = 20)
    private String status;

    public String getLanguageCode() {
        return languageCode;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public String getValue() {
        return value;
    }

    public String getStatus() {
        return status;
    }
}
