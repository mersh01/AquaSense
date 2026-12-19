package com.aquasense.helpdesk.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

public interface SupportTicketMessageRepository extends Repository<SupportTicketMessageEntity, UUID> {

    SupportTicketMessageEntity save(SupportTicketMessageEntity message);

    Page<SupportTicketMessageEntity> findByTenantIdAndTicketIdOrderByCreatedAtDescIdDesc(
            UUID tenantId, UUID ticketId, Pageable pageable);

    Optional<SupportTicketMessageEntity> findByTenantIdAndTicketIdAndId(UUID tenantId, UUID ticketId, UUID id);

    Optional<SupportTicketMessageEntity> findByTenantIdAndTicketIdAndAuthorIdAndOperationId(
            UUID tenantId, UUID ticketId, UUID authorId, UUID operationId);
}
