package com.aquasense.customer.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ServiceConnectionStatusHistoryRepository
        extends JpaRepository<ServiceConnectionStatusHistoryEntity, UUID> {

    List<ServiceConnectionStatusHistoryEntity> findByTenantIdAndConnectionIdOrderByChangedAtDesc(
            UUID tenantId, UUID connectionId);
}