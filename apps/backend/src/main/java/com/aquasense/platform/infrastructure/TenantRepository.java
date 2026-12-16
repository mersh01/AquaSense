package com.aquasense.platform.infrastructure;

import com.aquasense.platform.api.TenantStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<TenantEntity, UUID> {

    boolean existsByCode(String code);

    Optional<TenantEntity> findByCode(String code);

    List<TenantEntity> findByStatusAndNationalReportingParticipantTrue(TenantStatus status);
}