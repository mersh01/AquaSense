package com.aquasense.fieldwork.infrastructure;

import com.aquasense.fieldwork.api.FieldSubmission;
import com.aquasense.inventory.api.FieldStockApi;
import com.aquasense.maintenance.api.AssignedWorkApi;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Each technician submission is immutable apart from the decision and processing result. */
@Entity
@Table(name = "field_work_reviews")
public class FieldReview {
    @Id private UUID id;
    private UUID tenantId, workOrderId, serviceConnectionId, organizationUnitId, customerId;
    private UUID technicianId, operationId, unitId, deviceId, previousDeviceId, decidedBy, processedBy;
    private Instant workRevision, submittedAt, measuredAt, decidedAt, processedAt;
    private String requestHash, issueType, status, serialNumber, model, notes, replacementReason, reason, readingStatus;
    private BigDecimal latitude, longitude, accuracyMeters, reading, oldReading;
    private UUID[] photoIds;

    protected FieldReview() {}

    public FieldReview(UUID tenant, AssignedWorkApi.Task task, UUID customer, FieldSubmission body,
                       String hash, UUID[] photos, FieldStockApi.Meter meter, UUID previous, String currentSerial) {
        id = UUID.randomUUID();
        tenantId = tenant;
        workOrderId = task.id();
        workRevision = task.updatedAt();
        serviceConnectionId = task.serviceConnectionId();
        organizationUnitId = task.organizationUnitId();
        customerId = customer;
        technicianId = task.assignedTo();
        operationId = body.operationId();
        requestHash = hash;
        submittedAt = Instant.now();
        issueType = task.issueType();
        status = "PENDING_REVIEW";
        previousDeviceId = previous;
        if (meter != null) {
            unitId = meter.unitId();
            deviceId = meter.deviceId();
            serialNumber = meter.serialNumber();
            model = meter.model();
        } else {
            serialNumber = currentSerial;
        }
        latitude = body.latitude();
        longitude = body.longitude();
        accuracyMeters = body.accuracyMeters();
        notes = body.notes();
        photoIds = photos.clone();
        measuredAt = body.measuredAt();
        reading = body.reading();
        oldReading = body.oldReading();
        replacementReason = body.replacementReason();
    }

    public void decide(UUID actor, boolean approve, String explanation) {
        if (!"PENDING_REVIEW".equals(status) || technicianId.equals(actor)) throw new IllegalStateException();
        decidedBy = actor;
        decidedAt = Instant.now();
        reason = approve ? null : explanation;
        status = approve ? "APPROVED" : "REJECTED";
    }

    public void processed(UUID actor, String result) {
        boolean manual = "METER_READING".equals(issueType);
        if (!(manual ? "PENDING_REVIEW" : "APPROVED").equals(status)) throw new IllegalStateException();
        processedBy = actor;
        processedAt = Instant.now();
        readingStatus = result;
        status = manual ? "SUBMITTED" : "PROCESSED";
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public UUID workOrderId() { return workOrderId; }
    public UUID serviceConnectionId() { return serviceConnectionId; }
    public UUID organizationUnitId() { return organizationUnitId; }
    public UUID customerId() { return customerId; }
    public UUID technicianId() { return technicianId; }
    public UUID unitId() { return unitId; }
    public UUID deviceId() { return deviceId; }
    public UUID previousDeviceId() { return previousDeviceId; }
    public UUID decidedBy() { return decidedBy; }
    public Instant workRevision() { return workRevision; }
    public String requestHash() { return requestHash; }
    public String issueType() { return issueType; }
    public String status() { return status; }
    public String serialNumber() { return serialNumber; }
    public String model() { return model; }
    public String notes() { return notes; }
    public String replacementReason() { return replacementReason; }
    public String reason() { return reason; }
    public String readingStatus() { return readingStatus; }
    public BigDecimal latitude() { return latitude; }
    public BigDecimal longitude() { return longitude; }
    public BigDecimal accuracyMeters() { return accuracyMeters; }
    public BigDecimal reading() { return reading; }
    public BigDecimal oldReading() { return oldReading; }
    public UUID[] photoIds() { return photoIds.clone(); }
    public Instant measuredAt() { return measuredAt; }
    public Instant submittedAt() { return submittedAt; }
    public Instant decidedAt() { return decidedAt; }
}
