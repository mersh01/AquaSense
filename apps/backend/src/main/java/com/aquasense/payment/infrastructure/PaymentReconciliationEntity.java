package com.aquasense.payment.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_reconciliations")
public class PaymentReconciliationEntity {

    public static final String STATUS_RECONCILED = "RECONCILED";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "payment_transaction_id", nullable = false)
    private UUID paymentTransactionId;

    @Column(name = "reconciliation_reference", nullable = false, length = 200)
    private String reconciliationReference;

    @Column(nullable = false, length = 30)
    private String status = STATUS_RECONCILED;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "reconciled_by_user_id", nullable = false)
    private UUID reconciledByUserId;

    @Column(name = "reconciled_at", nullable = false)
    private Instant reconciledAt = Instant.now();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public UUID getPaymentTransactionId() {
        return paymentTransactionId;
    }

    public void setPaymentTransactionId(UUID paymentTransactionId) {
        this.paymentTransactionId = paymentTransactionId;
    }

    public String getReconciliationReference() {
        return reconciliationReference;
    }

    public void setReconciliationReference(String reconciliationReference) {
        this.reconciliationReference = reconciliationReference;
    }

    public String getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public UUID getReconciledByUserId() {
        return reconciledByUserId;
    }

    public void setReconciledByUserId(UUID reconciledByUserId) {
        this.reconciledByUserId = reconciledByUserId;
    }

    public Instant getReconciledAt() {
        return reconciledAt;
    }

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (reconciledAt == null) {
            reconciledAt = Instant.now();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}