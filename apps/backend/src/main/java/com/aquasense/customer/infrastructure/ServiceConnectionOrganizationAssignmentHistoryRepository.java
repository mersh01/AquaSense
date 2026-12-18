package com.aquasense.customer.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceConnectionOrganizationAssignmentHistoryRepository
        extends JpaRepository<ServiceConnectionOrganizationAssignmentHistoryEntity, UUID> {

    Optional<ServiceConnectionOrganizationAssignmentHistoryEntity>
            findByTenantIdAndConnectionIdAndEffectiveUntilIsNull(UUID tenantId, UUID connectionId);

    List<ServiceConnectionOrganizationAssignmentHistoryEntity>
            findByTenantIdAndConnectionIdOrderByEffectiveFromAsc(UUID tenantId, UUID connectionId);

    @Query(
            """
            SELECT h FROM ServiceConnectionOrganizationAssignmentHistoryEntity h
            WHERE h.tenantId = :tenantId AND h.connectionId = :connectionId
              AND h.effectiveFrom <= :at
              AND (h.effectiveUntil IS NULL OR h.effectiveUntil > :at)
            ORDER BY h.effectiveFrom DESC
            """)
    List<ServiceConnectionOrganizationAssignmentHistoryEntity> findEffectiveAt(
            @Param("tenantId") UUID tenantId,
            @Param("connectionId") UUID connectionId,
            @Param("at") Instant at);
}