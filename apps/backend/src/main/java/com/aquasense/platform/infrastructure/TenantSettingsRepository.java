package com.aquasense.platform.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantSettingsRepository extends JpaRepository<TenantSettingsEntity, UUID> {

    List<TenantSettingsEntity> findByTenantIdOrderBySettingKeyAsc(UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<TenantSettingsEntity> findForUpdateByTenantIdOrderBySettingKeyAsc(UUID tenantId);

    Optional<TenantSettingsEntity> findByTenantIdAndSettingKey(UUID tenantId, String settingKey);
}