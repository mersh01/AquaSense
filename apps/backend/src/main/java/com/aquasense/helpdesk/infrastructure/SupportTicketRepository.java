package com.aquasense.helpdesk.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportTicketRepository extends JpaRepository<SupportTicketEntity, UUID> {

    Optional<SupportTicketEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from SupportTicketEntity t where t.tenantId = :tenantId and t.id = :id")
    Optional<SupportTicketEntity> findForUpdate(@Param("tenantId") UUID tenantId, @Param("id") UUID id);

    @Query(
            """
            SELECT t FROM SupportTicketEntity t
            WHERE t.tenantId = :tenantId
              AND (:status IS NULL OR t.status = :status)
              AND (:customerId IS NULL OR t.customerId = :customerId)
              AND (:organizationUnitId IS NULL OR t.organizationUnitId = :organizationUnitId)
            ORDER BY t.createdAt DESC
            """)
    Page<SupportTicketEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("customerId") UUID customerId,
            @Param("organizationUnitId") UUID organizationUnitId,
            Pageable pageable);

    @Query(
            """
            SELECT t FROM SupportTicketEntity t
            WHERE t.tenantId = :tenantId
              AND t.status NOT IN ('CLOSED', 'RESOLVED')
              AND (
                (t.firstRespondedAt IS NULL AND t.slaResponseDueAt IS NOT NULL AND t.slaResponseDueAt < :asOf)
                OR (t.resolvedAt IS NULL AND t.slaResolutionDueAt IS NOT NULL AND t.slaResolutionDueAt < :asOf)
              )
            ORDER BY t.slaResolutionDueAt ASC NULLS LAST, t.createdAt ASC
            """)
    List<SupportTicketEntity> findSlaOverdue(@Param("tenantId") UUID tenantId, @Param("asOf") Instant asOf);
}