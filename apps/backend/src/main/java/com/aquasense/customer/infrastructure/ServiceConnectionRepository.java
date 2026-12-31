package com.aquasense.customer.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceConnectionRepository extends JpaRepository<ServiceConnectionEntity, UUID> {

    Page<ServiceConnectionEntity> findByTenantId(UUID tenantId, Pageable pageable);

    @Query(
            """
            SELECT sc FROM ServiceConnectionEntity sc
            WHERE sc.tenantId = :tenantId
            AND (:status IS NULL OR :status = '' OR sc.status = :status)
            AND (:customerId IS NULL OR sc.customerId = :customerId)
            AND (:organizationUnitId IS NULL OR sc.organizationUnitId = :organizationUnitId)
            AND (
              :q IS NULL OR :q = ''
              OR LOWER(sc.connectionNumber) LIKE LOWER(CONCAT('%', :q, '%'))
              OR LOWER(COALESCE(sc.serviceAddress, '')) LIKE LOWER(CONCAT('%', :q, '%'))
              OR LOWER(sc.status) LIKE LOWER(CONCAT('%', :q, '%'))
            )
            """)
    Page<ServiceConnectionEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("customerId") UUID customerId,
            @Param("organizationUnitId") UUID organizationUnitId,
            @Param("q") String q,
            Pageable pageable);

    Optional<ServiceConnectionEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<ServiceConnectionEntity> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ServiceConnectionEntity> findLockedByTenantIdAndId(UUID tenantId, UUID id);

    List<ServiceConnectionEntity> findByTenantIdAndAccountId(UUID tenantId, UUID accountId);

    boolean existsByTenantIdAndConnectionNumber(UUID tenantId, String connectionNumber);

    @Query(
            """
            SELECT sc.id FROM ServiceConnectionEntity sc
            WHERE sc.tenantId = :tenantId AND sc.organizationUnitId IN :organizationUnitIds
            """)
    List<UUID> findIdsByTenantIdAndOrganizationUnitIdIn(
            @Param("tenantId") UUID tenantId, @Param("organizationUnitIds") Collection<UUID> organizationUnitIds);

    @Query(
            """
            SELECT DISTINCT sc.customerId FROM ServiceConnectionEntity sc
            WHERE sc.tenantId = :tenantId AND sc.organizationUnitId IN :organizationUnitIds
            """)
    List<UUID> findCustomerIdsByTenantIdAndOrganizationUnitIdIn(
            @Param("tenantId") UUID tenantId, @Param("organizationUnitIds") Collection<UUID> organizationUnitIds);
}