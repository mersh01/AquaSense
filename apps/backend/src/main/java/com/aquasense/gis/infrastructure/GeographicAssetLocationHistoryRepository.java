package com.aquasense.gis.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GeographicAssetLocationHistoryRepository
        extends JpaRepository<GeographicAssetLocationHistoryEntity, UUID> {

    Page<GeographicAssetLocationHistoryEntity> findByTenantIdAndGeographicAssetIdOrderByChangedAtDesc(
            UUID tenantId, UUID geographicAssetId, Pageable pageable);
}