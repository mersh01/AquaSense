package com.aquasense.helpdesk.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SupportTicketSequenceRepository extends JpaRepository<SupportTicketSequenceEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SupportTicketSequenceEntity s WHERE s.tenantId = :tenantId")
    Optional<SupportTicketSequenceEntity> findForUpdate(@Param("tenantId") UUID tenantId);
}