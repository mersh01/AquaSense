package com.aquasense.helpdesk.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "support_ticket_sequences")
public class SupportTicketSequenceEntity {

    @Id
    @Column(name = "tenant_id")
    private UUID tenantId;

    @Column(name = "next_value", nullable = false)
    private long nextValue;

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public long getNextValue() {
        return nextValue;
    }

    public void setNextValue(long nextValue) {
        this.nextValue = nextValue;
    }
}