package com.aquasense.inventory.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface MaterialCustodyTransferRepository extends JpaRepository<MaterialCustodyTransferEntity, UUID> {

    Optional<MaterialCustodyTransferEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from MaterialCustodyTransferEntity t where t.tenantId = :tenantId and t.id = :id")
    Optional<MaterialCustodyTransferEntity> findForUpdate(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    @Query(
            """
            SELECT t FROM MaterialCustodyTransferEntity t
            WHERE t.tenantId = :tenantId
              AND (:status IS NULL OR t.status = :status)
            """)
    Page<MaterialCustodyTransferEntity> search(
            @Param("tenantId") UUID tenantId, @Param("status") String status, Pageable pageable);

    @Query(
            """
            SELECT t FROM MaterialCustodyTransferEntity t
            WHERE t.tenantId = :tenantId
              AND (:status IS NULL OR t.status = :status)
              AND (t.fromUserId = :userId OR t.toUserId = :userId)
            """)
    Page<MaterialCustodyTransferEntity> searchForParticipant(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("status") String status,
            Pageable pageable);

    @Query(
            """
            SELECT t FROM MaterialCustodyTransferEntity t
            WHERE t.tenantId = :tenantId
              AND (:status IS NULL OR t.status = :status)
              AND (
                t.fromUserId = :userId
                OR t.toUserId = :userId
                OR t.organizationUnitId IN :organizationUnitIds
              )
            """)
    Page<MaterialCustodyTransferEntity> searchForOrganization(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("organizationUnitIds") Collection<UUID> organizationUnitIds,
            @Param("status") String status,
            Pageable pageable);
}
