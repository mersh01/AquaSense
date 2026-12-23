package com.aquasense.customer.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "service_connections")
public class ServiceConnectionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "organization_unit_id", nullable = false)
    private UUID organizationUnitId;

    @Column(name = "service_boundary_id")
    private UUID serviceBoundaryId;

    @Column(name = "connection_number", nullable = false, length = 100)
    private String connectionNumber;

    @Column(name = "service_type", nullable = false, length = 50)
    private String serviceType;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "service_address")
    private String serviceAddress;

    @Column(name = "service_latitude")
    private BigDecimal serviceLatitude;

    @Column(name = "service_longitude")
    private BigDecimal serviceLongitude;

    @Column(name = "service_location_source", length = 50)
    private String serviceLocationSource;

    @Column(name = "service_location_accuracy_meters")
    private BigDecimal serviceLocationAccuracyMeters;

    @Column(name = "installed_at")
    private Instant installedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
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

    public UUID getCustomerId() {
        return customerId;
    }

    public void setCustomerId(UUID customerId) {
        this.customerId = customerId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public void setAccountId(UUID accountId) {
        this.accountId = accountId;
    }

    public UUID getOrganizationUnitId() {
        return organizationUnitId;
    }

    public void setOrganizationUnitId(UUID organizationUnitId) {
        this.organizationUnitId = organizationUnitId;
    }

    public UUID getServiceBoundaryId() {
        return serviceBoundaryId;
    }

    public void setServiceBoundaryId(UUID serviceBoundaryId) {
        this.serviceBoundaryId = serviceBoundaryId;
    }

    public String getConnectionNumber() {
        return connectionNumber;
    }

    public void setConnectionNumber(String connectionNumber) {
        this.connectionNumber = connectionNumber;
    }

    public String getServiceType() {
        return serviceType;
    }

    public void setServiceType(String serviceType) {
        this.serviceType = serviceType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getServiceAddress() {
        return serviceAddress;
    }

    public void setServiceAddress(String serviceAddress) {
        this.serviceAddress = serviceAddress;
    }

    public BigDecimal getServiceLatitude() {
        return serviceLatitude;
    }

    public void setServiceLatitude(BigDecimal serviceLatitude) {
        this.serviceLatitude = serviceLatitude;
    }

    public BigDecimal getServiceLongitude() {
        return serviceLongitude;
    }

    public void setServiceLongitude(BigDecimal serviceLongitude) {
        this.serviceLongitude = serviceLongitude;
    }

    public String getServiceLocationSource() {
        return serviceLocationSource;
    }

    public void setServiceLocationSource(String serviceLocationSource) {
        this.serviceLocationSource = serviceLocationSource;
    }

    public BigDecimal getServiceLocationAccuracyMeters() {
        return serviceLocationAccuracyMeters;
    }

    public void setServiceLocationAccuracyMeters(BigDecimal serviceLocationAccuracyMeters) {
        this.serviceLocationAccuracyMeters = serviceLocationAccuracyMeters;
    }

    public Instant getInstalledAt() {
        return installedAt;
    }

    public void setInstalledAt(Instant installedAt) {
        this.installedAt = installedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}