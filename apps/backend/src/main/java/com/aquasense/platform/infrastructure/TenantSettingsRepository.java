package com.aquasense.platform.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantSettingsRepository extends JpaRepository<TenantSettingsEntity, UUID> {

    List<TenantSettingsEntity> findByTenantIdOrderBySettingKeyAsc(UUID tenantId);

    Optional<TenantSettingsEntity> findByTenantIdAndSettingKey(UUID tenantId, String settingKey);
}