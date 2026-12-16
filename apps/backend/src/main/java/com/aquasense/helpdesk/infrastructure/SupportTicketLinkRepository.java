package com.aquasense.helpdesk.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportTicketLinkRepository extends JpaRepository<SupportTicketLinkEntity, UUID> {

    List<SupportTicketLinkEntity> findByTenantIdAndTicketIdOrderByCreatedAtAsc(UUID tenantId, UUID ticketId);

    Optional<SupportTicketLinkEntity> findByTenantIdAndTicketIdAndId(UUID tenantId, UUID ticketId, UUID linkId);

    boolean existsByTenantIdAndTicketIdAndLinkTypeAndLinkedEntityId(
            UUID tenantId, UUID ticketId, String linkType, UUID linkedEntityId);
}