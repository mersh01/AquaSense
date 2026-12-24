package com.aquasense.inventory.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface MaterialEventRepository extends JpaRepository<MaterialEventEntity, UUID> {

    Page<MaterialEventEntity> findByTenantIdAndMaterialRequestIdOrderByCreatedAtDesc(
            UUID tenantId, UUID materialRequestId, Pageable pageable);
}