package com.aquasense.gis.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GeographicAssetRepository extends JpaRepository<GeographicAssetEntity, UUID> {

    Optional<GeographicAssetEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<GeographicAssetEntity> findByTenantIdAndLinkedDeviceId(UUID tenantId, UUID linkedDeviceId);

    Optional<GeographicAssetEntity> findByTenantIdAndLinkedWorkOrderId(UUID tenantId, UUID linkedWorkOrderId);

    Optional<GeographicAssetEntity> findByTenantIdAndLinkedServiceConnectionId(
            UUID tenantId, UUID linkedServiceConnectionId);

    @Query(
            """
            SELECT a FROM GeographicAssetEntity a
            WHERE a.tenantId = :tenantId
              AND (:organizationUnitId IS NULL OR a.organizationUnitId = :organizationUnitId)
              AND (:assetType IS NULL OR a.assetType = :assetType)
            """)
    Page<GeographicAssetEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("organizationUnitId") UUID organizationUnitId,
            @Param("assetType") String assetType,
            Pageable pageable);

    @Query(
            """
            SELECT a FROM GeographicAssetEntity a
            WHERE a.tenantId = :tenantId
              AND a.geometryType = 'POINT'
              AND a.latitude BETWEEN :minLat AND :maxLat
              AND a.longitude BETWEEN :minLon AND :maxLon
              AND (:organizationUnitId IS NULL OR a.organizationUnitId = :organizationUnitId)
            """)
    Page<GeographicAssetEntity> searchPointsInBoundingBox(
            @Param("tenantId") UUID tenantId,
            @Param("minLat") BigDecimal minLat,
            @Param("maxLat") BigDecimal maxLat,
            @Param("minLon") BigDecimal minLon,
            @Param("maxLon") BigDecimal maxLon,
            @Param("organizationUnitId") UUID organizationUnitId,
            Pageable pageable);

    @Query(
            """
            SELECT a FROM GeographicAssetEntity a
            WHERE a.tenantId = :tenantId
              AND a.geometryType = 'POINT'
              AND a.latitude BETWEEN :minLat AND :maxLat
              AND a.longitude BETWEEN :minLon AND :maxLon
              AND a.organizationUnitId IN :organizationUnitIds
            """)
    List<GeographicAssetEntity> findPointsInBoundingBoxForOrgUnits(
            @Param("tenantId") UUID tenantId,
            @Param("minLat") BigDecimal minLat,
            @Param("maxLat") BigDecimal maxLat,
            @Param("minLon") BigDecimal minLon,
            @Param("maxLon") BigDecimal maxLon,
            @Param("organizationUnitIds") Collection<UUID> organizationUnitIds);
}