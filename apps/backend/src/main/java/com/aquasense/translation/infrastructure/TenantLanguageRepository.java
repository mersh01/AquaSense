package com.aquasense.translation.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantLanguageRepository extends JpaRepository<TenantLanguageEntity, UUID> {

    List<TenantLanguageEntity> findByTenantIdOrderByCodeAsc(UUID tenantId);

    Optional<TenantLanguageEntity> findByTenantIdAndCode(UUID tenantId, String code);

    Optional<TenantLanguageEntity> findByTenantIdAndDefaultLanguageTrue(UUID tenantId);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);
}
