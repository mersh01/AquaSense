package com.aquasense.maintenance.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkOrderEvidencePhotoRepository extends JpaRepository<WorkOrderEvidencePhotoEntity, UUID> {

    List<WorkOrderEvidencePhotoEntity> findByTenantIdAndEvidenceIdOrderByIdAsc(UUID tenantId, UUID evidenceId);
}