package com.aquasense.helpdesk.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupportTicketStatusHistoryRepository extends JpaRepository<SupportTicketStatusHistoryEntity, UUID> {

    List<SupportTicketStatusHistoryEntity> findByTenantIdAndTicketIdOrderByChangedAtAsc(
            UUID tenantId, UUID ticketId);
}