package com.aquasense.payment.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_statement_lines")
public class PaymentStatementLineEntity {

    public static final String MATCH_PENDING = "PENDING";
    public static final String MATCH_MATCHED = "MATCHED";
    public static final String MATCH_DISCREPANCY = "DISCREPANCY";

    public static final String DISCREPANCY_UNMATCHED_STATEMENT = "UNMATCHED_STATEMENT_LINE";
    public static final String DISCREPANCY_AMOUNT_MISMATCH = "AMOUNT_MISMATCH";
    public static final String DISCREPANCY_CURRENCY_MISMATCH = "CURRENCY_MISMATCH";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "provider_reference", nullable = false, length = 200)
    private String providerReference;

    @Column(nullable = false, precision = 20, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(name = "transaction_at", nullable = false)
    private Instant transactionAt;

    @Column(name = "match_status", nullable = false, length = 30)
    private String matchStatus = MATCH_PENDING;

    @Column(name = "discrepancy_type", length = 50)
    private String discrepancyType;

    @Column(name = "matched_payment_id")
    private UUID matchedPaymentId;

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

    public UUID getBatchId() {
        return batchId;
    }

    public void setBatchId(UUID batchId) {
        this.batchId = batchId;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public void setLineNumber(int lineNumber) {
        this.lineNumber = lineNumber;
    }

    public String getProviderReference() {
        return providerReference;
    }

    public void setProviderReference(String providerReference) {
        this.providerReference = providerReference;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public void setCurrencyCode(String currencyCode) {
        this.currencyCode = currencyCode;
    }

    public Instant getTransactionAt() {
        return transactionAt;
    }

    public void setTransactionAt(Instant transactionAt) {
        this.transactionAt = transactionAt;
    }

    public String getMatchStatus() {
        return matchStatus;
    }

    public void setMatchStatus(String matchStatus) {
        this.matchStatus = matchStatus;
    }

    public String getDiscrepancyType() {
        return discrepancyType;
    }

    public void setDiscrepancyType(String discrepancyType) {
        this.discrepancyType = discrepancyType;
    }

    public UUID getMatchedPaymentId() {
        return matchedPaymentId;
    }

    public void setMatchedPaymentId(UUID matchedPaymentId) {
        this.matchedPaymentId = matchedPaymentId;
    }

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}