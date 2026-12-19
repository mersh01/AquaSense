package com.aquasense.maintenance.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.maintenance.api.AssignedWorkApi;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderFieldActionRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import com.aquasense.shared.tenant.TenantContext;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AssignedWorkOrderService implements AssignedWorkApi {

    private static final Set<String> METER_TASKS =
            Set.of("METER_INSTALLATION", "METER_REPLACEMENT", "METER_READING");
    private static final List<String> STATUSES = List.of(WorkOrderEntity.STATUS_SCHEDULED,
            WorkOrderEntity.STATUS_ASSIGNED, WorkOrderEntity.STATUS_IN_PROGRESS,
            WorkOrderEntity.STATUS_COMPLETED, WorkOrderEntity.STATUS_CANCELLED);

    private final TechnicianAssignmentService assignments;
    private final WorkOrderRepository orders;
    private final MaintenanceRequestRepository requests;
    private final ServiceConnectionQueryApi connections;
    private final WorkOrderManagementService management;
    private final WorkOrderEvidenceService evidence;
    private final WorkOrderSiteLocationService locations;
    private final WorkOrderFieldActionRepository actions;
    private final ObjectMapper mapper;

    public AssignedWorkOrderService(
            TechnicianAssignmentService assignments, WorkOrderRepository orders, MaintenanceRequestRepository requests,
            ServiceConnectionQueryApi connections, WorkOrderManagementService management, WorkOrderEvidenceService evidence,
            WorkOrderSiteLocationService locations, WorkOrderFieldActionRepository actions, ObjectMapper mapper) {
        this.assignments = assignments;
        this.orders = orders;
        this.requests = requests;
        this.connections = connections;
        this.management = management;
        this.evidence = evidence;
        this.locations = locations;
        this.actions = actions;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public AssignedPage list(int page, int size, String status) {
        UUID tenant = TenantContext.requireTenantId();
        UUID user = assignments.requireFieldUser(tenant);
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE
                || (status != null && !STATUSES.contains(status))) {
            throw new InvalidFieldActionException("Invalid work order page, size or status");
        }
        List<UUID> units = assignments.fieldUnits(tenant, user);
        Map<String, Long> summary = new LinkedHashMap<>();
        STATUSES.forEach(key -> summary.put(key, 0L));
        if (units.isEmpty()) {
            return new AssignedPage(List.of(), page, size, 0, 0, summary);
        }
        orders.assignedCounts(tenant, user, units).forEach(row -> summary.put(row.getStatus(), row.getTotal()));
        Page<Detail> result = orders.assignedOrders(tenant, user, units, status, PageRequest.of(page, size))
                .map(row -> detail(row.getWorkOrder(), row.getMaintenanceRequest()));
        return new AssignedPage(result.getContent(), page, size, result.getTotalElements(), result.getTotalPages(), summary);
    }

    @Transactional(readOnly = true)
    public Detail get(UUID id) {
        WorkOrderEntity order = assignments.requireFieldOrder(id, false);
        return detail(order, requestFor(order));
    }

    @Transactional
    public Detail act(UUID id, Command command) {
        LockedAssignment assignment = new LockedAssignment(assignments.requireFieldOrder(id, true));
        WorkOrderEntity order = assignment.order();
        String hash = fingerprint(command);
        var prior = actions.find(order, command.operationId());
        if (prior.isPresent()) {
            var receipt = prior.get();
            if (!id.equals(receipt.workOrderId()) || !hash.equals(receipt.requestHash())) {
                throw new FieldActionConflictException("Operation ID already used for different work");
            }
            return readReceipt(receipt.result());
        }
        requireFresh(order, command.expectedUpdatedAt());
        MaintenanceRequestEntity request = requestFor(order);
        validateAction(order, request, command);
        String notes = command.notes() == null || command.notes().isBlank() ? null : command.notes();
        List<String> photos = command.photoUris() == null ? List.of() : command.photoUris();
        if (notes != null || !photos.isEmpty()) {
            evidence.recordFieldEvidence(assignment, notes, photos);
        }
        if (command.latitude() != null) {
            locations.updateSiteLocation(id, command.latitude().setScale(7, RoundingMode.HALF_UP),
                    command.longitude().setScale(7, RoundingMode.HALF_UP), "GPS",
                    command.accuracyMeters() == null ? null : command.accuracyMeters().setScale(2, RoundingMode.HALF_UP));
        }
        management.applyFieldAction(assignment, command.action(), notes);
        orders.flush();
        Detail result = detail(order, request);
        // A concurrent operation on a different order may have claimed the same caller's key.
        // Throwing here rolls back all changes made by this transaction, including evidence.
        if (!actions.save(order, command.operationId(), command.action().name(), hash, writeReceipt(result))) {
            throw new FieldActionConflictException("Operation ID already used for different work");
        }
        return result;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Task requireAssigned(UUID workOrderId, Instant expectedUpdatedAt) {
        WorkOrderEntity order = lockInProgress(workOrderId).order();
        if (expectedUpdatedAt != null) {
            requireFresh(order, expectedUpdatedAt);
        }
        MaintenanceRequestEntity request = requestFor(order);
        return new Task(order.getId(), request.getServiceConnectionId(), order.getOrganizationUnitId(),
                order.getAssignedTo(), request.getIssueType(), order.getUpdatedAt());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void completeAssigned(UUID workOrderId, String notes) {
        management.applyFieldAction(lockInProgress(workOrderId), Action.COMPLETE, notes);
    }

    private LockedAssignment lockInProgress(UUID id) {
        WorkOrderEntity order = assignments.requireFieldOrder(id, true);
        if (!WorkOrderEntity.STATUS_IN_PROGRESS.equals(order.getStatus())) {
            throw new FieldActionConflictException("Work order must be in progress");
        }
        return new LockedAssignment(order);
    }

    private static void requireFresh(WorkOrderEntity order, Instant expected) {
        if (!order.getUpdatedAt().equals(expected)) {
            throw new FieldActionConflictException("Work order changed; refresh and review the assignment");
        }
    }

    private static void validateAction(WorkOrderEntity order, MaintenanceRequestEntity request, Command command) {
        boolean assigned = WorkOrderEntity.STATUS_ASSIGNED.equals(order.getStatus());
        boolean started = WorkOrderEntity.STATUS_IN_PROGRESS.equals(order.getStatus());
        boolean allowed = switch (command.action()) {
            case ACCEPT -> assigned && order.getAcceptedAt() == null;
            case START -> assigned && order.getAcceptedAt() != null;
            case NOTE -> assigned || started;
            case COMPLETE -> started;
        };
        if (!allowed) {
            throw new FieldActionConflictException("Action is unavailable for this work order state");
        }
        if (command.action() == Action.COMPLETE
                && METER_TASKS.contains(request.getIssueType().strip().toUpperCase(Locale.ROOT))) {
            throw new FieldActionConflictException("Meter tasks require the specialized fieldwork workflow");
        }
        if (command.action() == Action.NOTE && (command.notes() == null || command.notes().isBlank())) {
            throw new InvalidFieldActionException("Inspection notes required");
        }
        if ((command.latitude() == null) != (command.longitude() == null)
                || (command.latitude() == null && command.accuracyMeters() != null)) {
            throw new InvalidFieldActionException("A location requires both latitude and longitude");
        }
    }

    private MaintenanceRequestEntity requestFor(WorkOrderEntity order) {
        return requests.findByTenantIdAndId(order.getTenantId(), order.getMaintenanceRequestId())
                .orElseThrow(() -> new WorkOrderNotFoundException(order.getId()));
    }

    private Detail detail(WorkOrderEntity order, MaintenanceRequestEntity request) {
        return new Detail(order.getId(), order.getStatus(), order.getUpdatedAt(), order.getAssignedTo(),
                order.getNotes(), order.getSiteLatitude(), order.getSiteLongitude(), order.getScheduledAt(),
                request.getId(), request.getIssueType(), request.getDescription(), request.getPriority(),
                request.getServiceConnectionId(), address(order, request.getServiceConnectionId()), order.getAcceptedAt(),
                order.getOrganizationUnitId(), request.getDeviceId(), order.getCompletedAt());
    }

    private String address(WorkOrderEntity order, UUID connectionId) {
        if (connectionId == null) {
            return null;
        }
        UUID tenant = order.getTenantId();
        return connections.findConnection(tenant, connectionId)
                .filter(connection -> order.getOrganizationUnitId().equals(connection.organizationUnitId()))
                .flatMap(connection -> connections.listConnectionsForCustomer(tenant, connection.customerId()).stream()
                        .filter(row -> connectionId.equals(row.id())
                                && order.getOrganizationUnitId().equals(row.organizationUnitId()))
                        .findFirst())
                .map(ServiceConnectionQueryApi.CustomerConnectionRef::serviceAddress)
                .orElse(null);
    }

    private String fingerprint(Command command) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(command)));
        } catch (NoSuchAlgorithmException | JsonProcessingException ex) {
            throw new IllegalStateException("Cannot fingerprint field action", ex);
        }
    }

    private String writeReceipt(Detail result) {
        try {
            return mapper.writeValueAsString(result);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot save field action receipt", ex);
        }
    }

    private Detail readReceipt(String result) {
        try {
            return mapper.readValue(result, Detail.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot read field action receipt", ex);
        }
    }

    /** Only minted after assignment, tenant, permission and unit checks under the work-order lock. */
    static final class LockedAssignment {
        private final WorkOrderEntity order;

        private LockedAssignment(WorkOrderEntity order) {
            this.order = order;
        }

        WorkOrderEntity order() {
            return order;
        }
    }

    public enum Action {
        ACCEPT, START, NOTE, COMPLETE;

        @JsonCreator
        public static Action parse(String action) {
            return valueOf(action);
        }
    }

    public record Command(
            @NotNull UUID operationId, @NotNull Instant expectedUpdatedAt, @NotNull Action action,
            @Size(max = 2000) String notes,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @DecimalMin("0") @DecimalMax("99999999.99") BigDecimal accuracyMeters,
            @Size(max = 10) List<@NotNull @Pattern(regexp =
                    "aquasense-file://[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}") String> photoUris) {}

    public record AssignedPage(List<Detail> content, int page, int size, long totalElements, int totalPages,
                               Map<String, Long> summary) {}

    public record Detail(UUID id, String status, Instant updatedAt, UUID assignedTo, String notes,
                         BigDecimal siteLatitude, BigDecimal siteLongitude, Instant scheduledAt,
                         UUID maintenanceRequestId, String issueType, String description, String priority,
                         UUID serviceConnectionId, String address, Instant acceptedAt, UUID organizationUnitId,
                         UUID deviceId, Instant completedAt) {}
}
