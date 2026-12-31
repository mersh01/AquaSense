package com.aquasense.translation.application;

import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import com.aquasense.translation.infrastructure.TenantLanguageEntity;
import com.aquasense.translation.infrastructure.TenantLanguageRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TranslationBootstrapService {

    private final TenantLanguageRepository tenantLanguageRepository;
    private final TenantDatabaseSynchronization tenantDatabaseSynchronization;
    private final JdbcTemplate jdbcTemplate;

    public TranslationBootstrapService(
            TenantLanguageRepository tenantLanguageRepository,
            TenantDatabaseSynchronization tenantDatabaseSynchronization,
            JdbcTemplate jdbcTemplate) {
        this.tenantLanguageRepository = tenantLanguageRepository;
        this.tenantDatabaseSynchronization = tenantDatabaseSynchronization;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void bootstrapTenant(UUID tenantId) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        if (tenantLanguageRepository.existsByTenantIdAndCode(tenantId, TranslationLookupService.ENGLISH)) {
            return;
        }
        TenantLanguageEntity english = new TenantLanguageEntity();
        english.setTenantId(tenantId);
        english.setCode(TranslationLookupService.ENGLISH);
        english.setName("English");
        english.setEnabled(true);
        english.setDefaultLanguage(true);
        tenantLanguageRepository.saveAndFlush(english);
        jdbcTemplate.update(
                """
                INSERT INTO tenant_translation_versions (tenant_id, language_code, version)
                VALUES (?, ?, 1)
                ON CONFLICT (tenant_id, language_code) DO NOTHING
                """,
                tenantId,
                TranslationLookupService.ENGLISH);
    }
}
