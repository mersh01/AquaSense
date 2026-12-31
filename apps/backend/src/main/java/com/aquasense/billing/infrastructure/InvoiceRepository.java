package com.aquasense.billing.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<InvoiceEntity, UUID> {

    Optional<InvoiceEntity> findByTenantIdAndId(UUID tenantId, UUID invoiceId);

    List<InvoiceEntity> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InvoiceEntity i WHERE i.tenantId = :tenantId AND i.id = :invoiceId")
    Optional<InvoiceEntity> findByTenantIdAndIdForUpdate(
            @Param("tenantId") UUID tenantId, @Param("invoiceId") UUID invoiceId);

    boolean existsByTenantIdAndBillingPeriodIdAndServiceConnectionIdAndStatus(
            UUID tenantId, UUID billingPeriodId, UUID serviceConnectionId, String status);

    boolean existsByTenantIdAndReplacesInvoiceIdAndStatus(UUID tenantId, UUID replacesInvoiceId, String status);

    Page<InvoiceEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    Page<InvoiceEntity> findByTenantIdAndBillingPeriodIdOrderByCreatedAtDesc(
            UUID tenantId, UUID billingPeriodId, Pageable pageable);

    Page<InvoiceEntity> findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
            UUID tenantId, UUID customerId, Pageable pageable);

    Page<InvoiceEntity> findByTenantIdAndCustomerIdAndStatusOrderByCreatedAtDesc(
            UUID tenantId, UUID customerId, String status, Pageable pageable);

    @Query(
            """
            SELECT i FROM InvoiceEntity i
            WHERE i.tenantId = :tenantId
              AND (:billingPeriodId IS NULL OR i.billingPeriodId = :billingPeriodId)
              AND (:customerId IS NULL OR i.customerId = :customerId)
              AND (
                :q IS NULL OR :q = ''
                OR LOWER(i.invoiceNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(i.status) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            """)
    Page<InvoiceEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("billingPeriodId") UUID billingPeriodId,
            @Param("customerId") UUID customerId,
            @Param("q") String q,
            Pageable pageable);

    List<InvoiceEntity> findByTenantIdAndStatus(UUID tenantId, String status);

    List<InvoiceEntity> findByTenantIdAndCustomerIdAndStatus(UUID tenantId, UUID customerId, String status);

    List<InvoiceEntity> findByTenantIdAndStatusAndServiceConnectionIdIn(
            UUID tenantId, String status, Collection<UUID> serviceConnectionIds);

    @Query(
            """
            SELECT i.serviceConnectionId FROM InvoiceEntity i
            WHERE i.tenantId = :tenantId
              AND i.billingPeriodId = :billingPeriodId
              AND i.status = 'ISSUED'
            """)
    Set<UUID> findServiceConnectionIdsByTenantIdAndBillingPeriodId(
            @Param("tenantId") UUID tenantId, @Param("billingPeriodId") UUID billingPeriodId);
}