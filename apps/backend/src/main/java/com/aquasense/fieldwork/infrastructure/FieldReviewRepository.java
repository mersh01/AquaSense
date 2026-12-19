package com.aquasense.fieldwork.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface FieldReviewRepository extends JpaRepository<FieldReview, UUID> {
    Optional<FieldReview> findFirstByTenantIdAndWorkOrderIdOrderBySubmittedAtDesc(UUID tenant, UUID order);
    Optional<FieldReview> findByTenantIdAndTechnicianIdAndOperationId(UUID tenant, UUID technician, UUID operation);
    Optional<FieldReview> findByTenantIdAndCustomerIdAndId(UUID tenant, UUID customer, UUID id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FieldReview> findLockedByTenantIdAndCustomerIdAndId(UUID tenant, UUID customer, UUID id);
    Page<FieldReview> findByTenantIdAndCustomerIdAndServiceConnectionIdInOrderBySubmittedAtDesc(
            UUID tenant, UUID customer, Collection<UUID> connections, Pageable page);
}
