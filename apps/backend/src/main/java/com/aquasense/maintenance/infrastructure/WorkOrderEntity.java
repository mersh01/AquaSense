package com.aquasense.maintenance.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "work_orders")
public class WorkOrderEntity {

    public static final String STATUS_SCHEDULED = "SCHEDULED";
    public static final String STATUS_ASSIGNED = "ASSIGNED";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "work_order_number", nullable = false, length = 20)
    private String workOrderNumber;

    @Column(name = "maintenance_request_id", nullable = false)
    private UUID maintenanceRequestId;

    @Column(name = "assigned_to")
    private UUID assignedTo;

    @Column(name = "organization_unit_id", nullable = false)
    private UUID organizationUnitId;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column
    private String notes;

    @Column(name = "site_latitude")
    private BigDecimal siteLatitude;

    @Column(name = "site_longitude")
    private BigDecimal siteLongitude;

    @Column(name = "site_location_source", length = 50)
    private String siteLocationSource;

    @Column(name = "site_location_accuracy_meters")
    private BigDecimal siteLocationAccuracyMeters;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = createdAt;
        }
    }

    /** PostgreSQL timestamps have microsecond precision. Evidence-only changes also need a new version. */
    @PreUpdate
    public void touch() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        updatedAt = now.isAfter(updatedAt) ? now : updatedAt.plus(1, ChronoUnit.MICROS);
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public String getWorkOrderNumber() {
        return workOrderNumber;
    }

    public void setWorkOrderNumber(String workOrderNumber) {
        this.workOrderNumber = workOrderNumber;
    }

    public UUID getMaintenanceRequestId() {
        return maintenanceRequestId;
    }

    public void setMaintenanceRequestId(UUID maintenanceRequestId) {
        this.maintenanceRequestId = maintenanceRequestId;
    }

    public UUID getAssignedTo() {
        return assignedTo;
    }

    public void setAssignedTo(UUID assignedTo) {
        if (!java.util.Objects.equals(this.assignedTo, assignedTo)) {
            acceptedAt = null;
        }
        this.assignedTo = assignedTo;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public void accept() {
        acceptedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getOrganizationUnitId() {
        return organizationUnitId;
    }

    public void setOrganizationUnitId(UUID organizationUnitId) {
        this.organizationUnitId = organizationUnitId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(Instant scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public BigDecimal getSiteLatitude() {
        return siteLatitude;
    }

    public void setSiteLatitude(BigDecimal siteLatitude) {
        this.siteLatitude = siteLatitude;
    }

    public BigDecimal getSiteLongitude() {
        return siteLongitude;
    }

    public void setSiteLongitude(BigDecimal siteLongitude) {
        this.siteLongitude = siteLongitude;
    }

    public String getSiteLocationSource() {
        return siteLocationSource;
    }

    public void setSiteLocationSource(String siteLocationSource) {
        this.siteLocationSource = siteLocationSource;
    }

    public BigDecimal getSiteLocationAccuracyMeters() {
        return siteLocationAccuracyMeters;
    }

    public void setSiteLocationAccuracyMeters(BigDecimal siteLocationAccuracyMeters) {
        this.siteLocationAccuracyMeters = siteLocationAccuracyMeters;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}