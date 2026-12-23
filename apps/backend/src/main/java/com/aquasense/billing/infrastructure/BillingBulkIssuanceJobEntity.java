package com.aquasense.billing.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "billing_bulk_issuance_jobs")
public class BillingBulkIssuanceJobEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "billing_period_id", nullable = false)
    private UUID billingPeriodId;

    @Column(name = "tariff_plan_id", nullable = false)
    private UUID tariffPlanId;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "page_size", nullable = false)
    private int pageSize;

    @Column(name = "max_connections", nullable = false)
    private int maxConnections;

    @Column(name = "connections_processed", nullable = false)
    private int connectionsProcessed;

    @Column(name = "issued_count", nullable = false)
    private int issuedCount;

    @Column(name = "skipped_count", nullable = false)
    private int skippedCount;

    @Column(name = "failed_count", nullable = false)
    private int failedCount;

    @Column(name = "total_connection_pages")
    private Integer totalConnectionPages;

    @Column(name = "next_page_index", nullable = false)
    private int nextPageIndex;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @Column(name = "active_worker_id")
    private UUID activeWorkerId;

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public UUID getBillingPeriodId() {
        return billingPeriodId;
    }

    public void setBillingPeriodId(UUID billingPeriodId) {
        this.billingPeriodId = billingPeriodId;
    }

    public UUID getTariffPlanId() {
        return tariffPlanId;
    }

    public void setTariffPlanId(UUID tariffPlanId) {
        this.tariffPlanId = tariffPlanId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public int getMaxConnections() {
        return maxConnections;
    }

    public void setMaxConnections(int maxConnections) {
        this.maxConnections = maxConnections;
    }

    public int getConnectionsProcessed() {
        return connectionsProcessed;
    }

    public void setConnectionsProcessed(int connectionsProcessed) {
        this.connectionsProcessed = connectionsProcessed;
    }

    public int getIssuedCount() {
        return issuedCount;
    }

    public void setIssuedCount(int issuedCount) {
        this.issuedCount = issuedCount;
    }

    public int getSkippedCount() {
        return skippedCount;
    }

    public void setSkippedCount(int skippedCount) {
        this.skippedCount = skippedCount;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public void setFailedCount(int failedCount) {
        this.failedCount = failedCount;
    }

    public Integer getTotalConnectionPages() {
        return totalConnectionPages;
    }

    public void setTotalConnectionPages(Integer totalConnectionPages) {
        this.totalConnectionPages = totalConnectionPages;
    }

    public int getNextPageIndex() {
        return nextPageIndex;
    }

    public void setNextPageIndex(int nextPageIndex) {
        this.nextPageIndex = nextPageIndex;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getLastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    public void setLastHeartbeatAt(Instant lastHeartbeatAt) {
        this.lastHeartbeatAt = lastHeartbeatAt;
    }

    public UUID getActiveWorkerId() {
        return activeWorkerId;
    }

    public void setActiveWorkerId(UUID activeWorkerId) {
        this.activeWorkerId = activeWorkerId;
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