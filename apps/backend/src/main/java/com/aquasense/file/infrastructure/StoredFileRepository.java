package com.aquasense.file.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StoredFileRepository extends JpaRepository<StoredFileEntity, UUID> {

    Optional<StoredFileEntity> findByTenantIdAndId(UUID tenantId, UUID id);
}