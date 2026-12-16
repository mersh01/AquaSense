package com.aquasense.helpdesk.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SupportTicketRepository extends JpaRepository<SupportTicketEntity, UUID> {

    Optional<SupportTicketEntity> findByTenantIdAndId(UUID tenantId, UUID id);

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
}