package com.aquasense.telemetry.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ManualMeterReadingSubmissionRepository extends JpaRepository<ManualMeterReadingSubmissionEntity, UUID> {

    Optional<ManualMeterReadingSubmissionEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(
            """
            SELECT s FROM ManualMeterReadingSubmissionEntity s
            WHERE s.tenantId = :tenantId
              AND (:deviceId IS NULL OR s.deviceId = :deviceId)
              AND (:approvalStatus IS NULL OR s.approvalStatus = :approvalStatus)
            ORDER BY s.submittedAt DESC
            """)
    Page<ManualMeterReadingSubmissionEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("deviceId") UUID deviceId,
            @Param("approvalStatus") String approvalStatus,
            Pageable pageable);
}
