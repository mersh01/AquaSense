package com.aquasense.maintenance.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkOrderPartUsedRepository extends JpaRepository<WorkOrderPartUsedEntity, UUID> {

    List<WorkOrderPartUsedEntity> findByTenantIdAndEvidenceIdOrderByIdAsc(UUID tenantId, UUID evidenceId);

    List<WorkOrderPartUsedEntity> findByTenantIdAndWorkOrderIdOrderByIdAsc(UUID tenantId, UUID workOrderId);
}