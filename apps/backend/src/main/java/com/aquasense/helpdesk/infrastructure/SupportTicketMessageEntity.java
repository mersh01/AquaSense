package com.aquasense.helpdesk.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "support_ticket_messages")
public class SupportTicketMessageEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "author_type", nullable = false, length = 12)
    private String authorType;

    @Column(name = "operation_id", nullable = false)
    private UUID operationId;

    @Column(nullable = false, length = 2000)
    private String body;

    @Column(name = "photo_id")
    private UUID photoId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SupportTicketMessageEntity() {}

    public SupportTicketMessageEntity(
            SupportTicketEntity ticket, UUID authorId, String authorType, UUID operationId, String body, UUID photoId) {
        this.tenantId = ticket.getTenantId();
        this.ticketId = ticket.getId();
        this.authorId = authorId;
        this.authorType = authorType;
        this.operationId = operationId;
        this.body = body;
        this.photoId = photoId;
        this.createdAt = Instant.now();
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public String getAuthorType() {
        return authorType;
    }

    public String getBody() {
        return body;
    }

    public UUID getPhotoId() {
        return photoId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
