package com.aquasense.maintenance.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkOrderFieldEvidenceRepository extends JpaRepository<WorkOrderFieldEvidenceEntity, UUID> {

    List<WorkOrderFieldEvidenceEntity> findByTenantIdAndWorkOrderIdOrderByRecordedAtDesc(
            UUID tenantId, UUID workOrderId);
}