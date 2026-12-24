package com.aquasense.fieldwork.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.fieldwork.api.FieldReviewView;
import com.aquasense.fieldwork.api.FieldSubmission;
import com.aquasense.fieldwork.infrastructure.FieldReview;
import com.aquasense.fieldwork.infrastructure.FieldReviewRepository;
import com.aquasense.file.api.FieldPhotoApi;
import com.aquasense.inventory.api.CustomerMaterialRegistrationApi;
import com.aquasense.inventory.api.FieldStockApi;
import com.aquasense.inventory.api.InventoryItemLookupApi;
import com.aquasense.maintenance.api.AssignedWorkApi;
import com.aquasense.maintenance.api.MaintenanceWorkOrderEvidenceQueryApi;
import com.aquasense.maintenance.api.WorkReviewApi;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.aquasense.fieldwork.application.FieldAccess.*;

@Service
@Transactional
public class FieldReviewService {
    private final FieldReviewRepository reviews;
    private final WorkReviewApi orders;
    private final AssignedWorkApi assignments;
    private final ServiceConnectionQueryApi connections;
    private final FieldPhotoApi photos;
    private final FieldAccess access;
    private final MeterFieldOperations meters;
    private final AuditRecordingApi audit;
    private final ObjectMapper mapper;
    private final CustomerMaterialRegistrationApi customerMaterialRegistration;
    private final MaintenanceWorkOrderEvidenceQueryApi workOrderEvidenceQuery;
    private final InventoryItemLookupApi inventoryItemLookup;

    FieldReviewService(FieldReviewRepository reviews, WorkReviewApi orders, AssignedWorkApi assignments,
                       ServiceConnectionQueryApi connections, FieldPhotoApi photos, FieldAccess access,
                       MeterFieldOperations meters, AuditRecordingApi audit, ObjectMapper mapper,
                       CustomerMaterialRegistrationApi customerMaterialRegistration,
                       MaintenanceWorkOrderEvidenceQueryApi workOrderEvidenceQuery,
                       InventoryItemLookupApi inventoryItemLookup) {
        this.reviews = reviews;
        this.orders = orders;
        this.assignments = assignments;
        this.connections = connections;
        this.photos = photos;
        this.access = access;
        this.meters = meters;
        this.audit = audit;
        this.mapper = mapper;
        this.customerMaterialRegistration = customerMaterialRegistration;
        this.workOrderEvidenceQuery = workOrderEvidenceQuery;
        this.inventoryItemLookup = inventoryItemLookup;
    }

    public List<FieldStockApi.Meter> available(UUID id, String query) {
        if (query.length() > 150) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var task = assignments.requireAssigned(id, null);
        access.lockOwner(task.serviceConnectionId(), task.organizationUnitId());
        return meters.available(task, query.strip());
    }

    public FieldReviewView technician(UUID orderId) {
        var order = orders.lock(orderId);
        access.requireAssigned(order);
        var review = latest(orderId);
        if (!review.technicianId().equals(order.assignee())) throw missing();
        return FieldReviewView.from(review);
    }

    public FieldReviewView submit(UUID orderId, FieldSubmission body) {
        var snapshot = orders.lock(orderId);
        access.requireAssigned(snapshot);
        UUID actor = access.actor();
        var hash = fingerprint(body);
        var prior = reviews.findByTenantIdAndTechnicianIdAndOperationId(access.tenant(), actor, body.operationId());
        if (prior.isPresent()) {
            if (!orderId.equals(prior.get().workOrderId()) || !hash.equals(prior.get().requestHash())) throw conflict();
            return FieldReviewView.from(prior.get());
        }
        var task = assignments.requireAssigned(orderId, body.expectedUpdatedAt());
        if (!"IN_PROGRESS".equals(snapshot.requestStatus()) || reviews
                .findFirstByTenantIdAndWorkOrderIdOrderBySubmittedAtDesc(access.tenant(), orderId)
                .filter(r -> !"REJECTED".equals(r.status())).isPresent()) throw conflict();
        var owner = access.lockOwner(task.serviceConnectionId(), task.organizationUnitId());
        UUID[] images = body.photoUris().stream().map(uri -> UUID.fromString(uri.substring("aquasense-file://".length())))
                .distinct().toArray(UUID[]::new);
        for (UUID id : images) photos.requireOwned(id, actor);
        var review = meters.prepare(task, owner, body, hash, images);
        if (MeterFieldOperations.READ.equals(task.issueType())) {
            meters.recordReading(review);
            assignments.completeAssigned(orderId, body.notes());
        }
        reviews.saveAndFlush(review);
        return record(review, "FIELD_SUBMITTED");
    }

    @Transactional(readOnly = true)
    public Page<FieldReviewView> mine(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        UUID tenant = access.tenant(), customer = access.customer();
        var ids = connections.listConnectionsForCustomer(tenant, customer).stream()
                .map(ServiceConnectionQueryApi.CustomerConnectionRef::id).toList();
        return reviews.findByTenantIdAndCustomerIdAndServiceConnectionIdInOrderBySubmittedAtDesc(
                tenant, customer, ids, PageRequest.of(page, size)).map(this::toCustomerView);
    }

    public FieldReviewView decide(UUID id, boolean approve, String reason) {
        UUID actor = access.actor();
        if (!approve && (reason == null || reason.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rejection reason is required");
        }
        var review = reviews.findLockedByTenantIdAndCustomerIdAndId(access.tenant(), access.customer(), id)
                .orElseThrow(FieldAccess::missing);
        if (review.technicianId().equals(actor)) throw denied();
        if (!"PENDING_REVIEW".equals(review.status())) throw conflict();
        access.requireCurrent(review, orders.lock(review.workOrderId()));
        review.decide(actor, approve, reason);
        return record(review, approve ? "FIELD_APPROVED" : "FIELD_REJECTED");
    }

    public Resource customerPhoto(UUID id, int index) {
        var review = reviews.findByTenantIdAndCustomerIdAndId(access.tenant(), access.customer(), id)
                .orElseThrow(FieldAccess::missing);
        if (!review.customerId().equals(access.lockOwner(review.serviceConnectionId(), review.organizationUnitId()))) {
            throw missing();
        }
        return photo(review, index);
    }

    private FieldReview managed(UUID orderId) {
        var review = latest(orderId);
        access.requireManager(review.organizationUnitId());
        return review;
    }

    public FieldReviewView manager(UUID orderId) {
        return FieldReviewView.from(managed(orderId));
    }

    public Resource managerPhoto(UUID orderId, UUID id, int index) {
        var review = managed(orderId);
        if (!review.id().equals(id)) throw missing();
        return photo(review, index);
    }

    public FieldReviewView process(UUID orderId, UUID id) {
        // Read the decision only after obtaining the order lock. Concurrent
        // retries cannot issue stock or submit a manual reading twice.
        var snapshot = orders.lock(orderId);
        var review = managed(orderId);
        if (!review.id().equals(id)) throw conflict();
        var actor = access.actor();
        if (actor.equals(review.technicianId()) || actor.equals(review.decidedBy())) throw denied();
        if ("PROCESSED".equals(review.status())) return FieldReviewView.from(review);
        if (!"APPROVED".equals(review.status())) throw conflict();
        access.requireCurrent(review, snapshot);
        var result = meters.processApproved(review);
        orders.complete(orderId);
        review.processed(actor, result);
        if (review.unitId() != null) {
            customerMaterialRegistration.registerProcessedFieldMeter(
                    access.tenant(),
                    review.id(),
                    review.workOrderId(),
                    review.customerId(),
                    review.serviceConnectionId(),
                    review.unitId(),
                    review.deviceId(),
                    actor);
        }
        var partLines = workOrderEvidenceQuery.listPartsUsedOnWorkOrder(review.tenantId(), review.workOrderId()).stream()
                .map(p -> new CustomerMaterialRegistrationApi.PartRegistrationLine(
                        p.inventoryItemId(), p.quantity(), p.stockMovementId()))
                .toList();
        customerMaterialRegistration.registerPartsForProcessedFieldReview(
                access.tenant(),
                review.id(),
                review.workOrderId(),
                review.customerId(),
                review.serviceConnectionId(),
                actor,
                partLines);
        return record(review, "FIELD_PROCESSED");
    }

    private FieldReview latest(UUID orderId) {
        return reviews.findFirstByTenantIdAndWorkOrderIdOrderBySubmittedAtDesc(access.tenant(), orderId)
                .orElseThrow(FieldAccess::missing);
    }

    private Resource photo(FieldReview review, int index) {
        UUID[] ids = review.photoIds();
        if (index < 0 || index >= ids.length) throw missing();
        return photos.open(ids[index]);
    }

    private FieldReviewView toCustomerView(FieldReview review) {
        var summaries = workOrderEvidenceQuery.listPartsUsedOnWorkOrder(review.tenantId(), review.workOrderId());
        var labels = inventoryItemLookup.labelsForItems(
                review.tenantId(),
                summaries.stream()
                        .map(MaintenanceWorkOrderEvidenceQueryApi.WorkOrderPartUsedSummary::inventoryItemId)
                        .toList());
        var parts = summaries.stream()
                .map(p -> {
                    var label = labels.get(p.inventoryItemId());
                    return new FieldReviewView.PendingWorkPartView(
                            p.inventoryItemId(),
                            label != null ? label.itemCode() : null,
                            label != null ? label.name() : null,
                            p.quantity(),
                            p.notes());
                })
                .toList();
        return FieldReviewView.from(review, parts);
    }

    private FieldReviewView record(FieldReview review, String action) {
        audit.recordTenantAction(access.tenant(), access.actor(), action, "FIELD_REVIEW", review.id(),
                Map.of(), Map.of("order", review.workOrderId().toString(), "status", review.status()));
        return toCustomerView(review);
    }

    private String fingerprint(FieldSubmission body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(body)));
        } catch (NoSuchAlgorithmException | JsonProcessingException e) {
            throw new IllegalStateException("Could not fingerprint field operation", e);
        }
    }
}
