package com.aquasense.inventory.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MaterialCustodyTransferLineRepository
        extends JpaRepository<MaterialCustodyTransferLineEntity, UUID> {

    List<MaterialCustodyTransferLineEntity> findByTenantIdAndTransferIdOrderByIdAsc(UUID tenantId, UUID transferId);
}
