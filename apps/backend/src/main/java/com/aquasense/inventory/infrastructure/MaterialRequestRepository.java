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

public interface MaterialRequestRepository extends JpaRepository<MaterialRequestEntity, UUID> {

    Optional<MaterialRequestEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<MaterialRequestEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MaterialRequestEntity r where r.tenantId = :tenantId and r.id = :id")
    Optional<MaterialRequestEntity> findForUpdate(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    @Query(
            """
            SELECT r FROM MaterialRequestEntity r
            WHERE r.tenantId = :tenantId
              AND (:status IS NULL OR r.status = :status)
            """)
    Page<MaterialRequestEntity> search(
            @Param("tenantId") UUID tenantId, @Param("status") String status, Pageable pageable);

    @Query(
            """
            SELECT r FROM MaterialRequestEntity r
            WHERE r.tenantId = :tenantId
              AND (:status IS NULL OR r.status = :status)
              AND (r.requesterUserId = :userId OR r.recipientUserId = :userId)
            """)
    Page<MaterialRequestEntity> searchForParticipant(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("status") String status,
            Pageable pageable);

    @Query(
            """
            SELECT r FROM MaterialRequestEntity r
            WHERE r.tenantId = :tenantId
              AND (:status IS NULL OR r.status = :status)
              AND r.organizationUnitId IN :organizationUnitIds
            """)
    Page<MaterialRequestEntity> searchForOrganizationUnits(
            @Param("tenantId") UUID tenantId,
            @Param("organizationUnitIds") Collection<UUID> organizationUnitIds,
            @Param("status") String status,
            Pageable pageable);

    @Query(
            """
            SELECT r FROM MaterialRequestEntity r
            WHERE r.tenantId = :tenantId
              AND (:status IS NULL OR r.status = :status)
              AND (
                r.requesterUserId = :userId
                OR r.recipientUserId = :userId
                OR r.organizationUnitId IN :organizationUnitIds
              )
            """)
    Page<MaterialRequestEntity> searchForOrganizationApprover(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("organizationUnitIds") Collection<UUID> organizationUnitIds,
            @Param("status") String status,
            Pageable pageable);

    @Query(
            """
            SELECT r FROM MaterialRequestEntity r
            WHERE r.tenantId = :tenantId
              AND r.recipientUserId = :recipientUserId
              AND r.status IN :statuses
            ORDER BY r.submittedAt DESC
            """)
    java.util.List<MaterialRequestEntity> findForRecipientWithStatuses(
            @Param("tenantId") UUID tenantId,
            @Param("recipientUserId") UUID recipientUserId,
            @Param("statuses") java.util.Collection<String> statuses);
}