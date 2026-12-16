package com.aquasense.alert.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AlertHistoryRepository extends JpaRepository<AlertHistoryEntity, UUID> {

    List<AlertHistoryEntity> findByTenantIdAndAlertIdOrderByCreatedAtAsc(UUID tenantId, UUID alertId);
}
