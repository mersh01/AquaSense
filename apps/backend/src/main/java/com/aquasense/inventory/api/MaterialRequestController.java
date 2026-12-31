package com.aquasense.inventory.api;

import com.aquasense.inventory.application.MaterialRequestManagementService;
import com.aquasense.inventory.application.MaterialRequestManagementService.ApproveLine;
import com.aquasense.inventory.application.MaterialRequestManagementService.HandoverLine;
import com.aquasense.inventory.application.MaterialRequestManagementService.MaterialRequestView;
import com.aquasense.inventory.application.MaterialRequestManagementService.ReceiveLine;
import com.aquasense.inventory.application.MaterialRequestManagementService.ReturnLine;
import com.aquasense.inventory.application.MaterialRequestManagementService.SubmitLine;
import com.aquasense.inventory.infrastructure.MaterialEventEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestLineEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/material-requests")
public class MaterialRequestController {

    private static final int MAX_PAGE_SIZE = 100;

    private final MaterialRequestManagementService materialRequestManagementService;

    public MaterialRequestController(MaterialRequestManagementService materialRequestManagementService) {
        this.materialRequestManagementService = materialRequestManagementService;
    }

    @GetMapping("/open-work-orders")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.request\")")
    List<OpenAssignedWorkOrderResponse> listOpenWorkOrders(
            @RequestParam(required = false) UUID organizationUnitId) {
        return materialRequestManagementService.listOpenAssignedWorkOrders(organizationUnitId).stream()
                .map(OpenAssignedWorkOrderResponse::from)
                .toList();
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.read\")")
    PagedMaterialRequestsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<MaterialRequestEntity> result = materialRequestManagementService.list(
                status, PageRequest.of(page, safeSize, Sort.by("submittedAt").descending()));
        return PagedMaterialRequestsResponse.from(
                result, materialRequestManagementService.labelsFor(result.getContent()));
    }

    @GetMapping("/{requestId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.read\")")
    MaterialRequestDetailResponse get(@PathVariable UUID requestId) {
        return labeledDetail(materialRequestManagementService.getView(requestId));
    }

    @GetMapping("/{requestId}/events")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.read\")")
    PagedMaterialEventsResponse listEvents(
            @PathVariable UUID requestId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        var result = materialRequestManagementService.listEvents(
                requestId, PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return PagedMaterialEventsResponse.from(result);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.request\")")
    MaterialRequestDetailResponse submit(@Valid @RequestBody SubmitMaterialRequest request) {
        return labeledDetail(materialRequestManagementService.submit(
                request.recipientUserId(),
                request.sourceStockLocationId(),
                request.organizationUnitId(),
                request.purpose(),
                request.workOrderId(),
                request.idempotencyKey(),
                request.lines().stream()
                        .map(line -> new SubmitLine(
                                line.inventoryItemId(), line.serialUnitId(), line.requestedQuantity()))
                        .toList()));
    }

    @PostMapping("/{requestId}/approve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.approve\")")
    MaterialRequestDetailResponse approve(
            @PathVariable UUID requestId, @Valid @RequestBody(required = false) ApproveMaterialRequest request) {
        List<ApproveLine> lines = request == null || request.lines() == null
                ? List.of()
                : request.lines().stream()
                        .map(line -> new ApproveLine(line.lineId(), line.approvedQuantity()))
                        .toList();
        return labeledDetail(materialRequestManagementService.approve(requestId, lines));
    }

    @PostMapping("/{requestId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.approve\")")
    MaterialRequestDetailResponse reject(
            @PathVariable UUID requestId, @Valid @RequestBody RejectMaterialRequest request) {
        return labeledDetail(materialRequestManagementService.reject(requestId, request.reason()));
    }

    @PostMapping("/{requestId}/cancel")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.request\")")
    MaterialRequestDetailResponse cancel(@PathVariable UUID requestId) {
        return labeledDetail(materialRequestManagementService.cancel(requestId));
    }

    @PostMapping("/{requestId}/hand-over")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.handover\")")
    MaterialRequestDetailResponse handOver(
            @PathVariable UUID requestId, @Valid @RequestBody HandoverMaterialRequest request) {
        List<HandoverLine> lines = request.lines().stream()
                .map(line -> new HandoverLine(line.lineId(), line.handedQuantity()))
                .toList();
        return labeledDetail(materialRequestManagementService.handOver(requestId, lines));
    }

    @PostMapping("/{requestId}/receive")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.receive\")")
    MaterialRequestDetailResponse receive(
            @PathVariable UUID requestId, @Valid @RequestBody ReceiveMaterialRequest request) {
        List<ReceiveLine> lines = request.lines().stream()
                .map(line -> new ReceiveLine(line.lineId(), line.receivedQuantity()))
                .toList();
        return labeledDetail(materialRequestManagementService.receive(requestId, lines));
    }

    @PostMapping("/{requestId}/return")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.return\")")
    MaterialRequestDetailResponse returnToStore(
            @PathVariable UUID requestId, @Valid @RequestBody ReturnMaterialRequest request) {
        List<ReturnLine> lines = request.lines().stream()
                .map(line -> new ReturnLine(line.lineId(), line.returnedQuantity()))
                .toList();
        return labeledDetail(materialRequestManagementService.returnToStore(requestId, lines));
    }

    private MaterialRequestDetailResponse labeledDetail(MaterialRequestView view) {
        return MaterialRequestDetailResponse.from(
                view, materialRequestManagementService.labelsFor(List.of(view.request())));
    }

    public record OpenAssignedWorkOrderResponse(
            UUID id,
            String number,
            String issueType,
            String connectionAddress,
            String status,
            UUID organizationUnitId) {

        static OpenAssignedWorkOrderResponse from(MaterialRequestWorkOrderApi.OpenAssignedWorkOrder order) {
            return new OpenAssignedWorkOrderResponse(
                    order.id(),
                    order.number(),
                    order.issueType(),
                    order.connectionAddress(),
                    order.status(),
                    order.organizationUnitId());
        }
    }

    public record SubmitMaterialRequest(
            @NotNull UUID recipientUserId,
            @NotNull UUID sourceStockLocationId,
            @NotNull UUID organizationUnitId,
            @NotBlank @Size(max = 50) String purpose,
            UUID workOrderId,
            @Size(max = 150) String idempotencyKey,
            @NotEmpty List<@Valid SubmitMaterialRequestLine> lines) {}

    public record SubmitMaterialRequestLine(
            @NotNull UUID inventoryItemId,
            UUID serialUnitId,
            @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal requestedQuantity) {}

    public record ApproveMaterialRequest(List<@Valid ApproveMaterialRequestLine> lines) {}

    public record ApproveMaterialRequestLine(
            @NotNull UUID lineId, @NotNull @Digits(integer = 16, fraction = 4) BigDecimal approvedQuantity) {}

    public record RejectMaterialRequest(@Size(max = 2000) String reason) {}

    public record HandoverMaterialRequest(@NotEmpty List<@Valid HandoverMaterialRequestLine> lines) {}

    public record HandoverMaterialRequestLine(
            @NotNull UUID lineId, @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal handedQuantity) {}

    public record ReceiveMaterialRequest(@NotEmpty List<@Valid ReceiveMaterialRequestLine> lines) {}

    public record ReceiveMaterialRequestLine(
            @NotNull UUID lineId, @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal receivedQuantity) {}

    public record ReturnMaterialRequest(@NotEmpty List<@Valid ReturnMaterialRequestLine> lines) {}

    public record ReturnMaterialRequestLine(
            @NotNull UUID lineId, @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal returnedQuantity) {}

    public record MaterialRequestSummaryResponse(
            UUID id,
            UUID requesterUserId,
            UUID recipientUserId,
            UUID sourceStockLocationId,
            UUID organizationUnitId,
            String purpose,
            UUID workOrderId,
            String status,
            String rejectionReason,
            Instant submittedAt,
            Instant decidedAt,
            UUID decidedByUserId,
            String workOrderNumber,
            String itemSummary) {

        static MaterialRequestSummaryResponse from(MaterialRequestEntity entity) {
            return from(entity, null);
        }

        static MaterialRequestSummaryResponse from(
                MaterialRequestEntity entity,
                MaterialRequestManagementService.MaterialRequestSummaryLabels labels) {
            return new MaterialRequestSummaryResponse(
                    entity.getId(),
                    entity.getRequesterUserId(),
                    entity.getRecipientUserId(),
                    entity.getSourceStockLocationId(),
                    entity.getOrganizationUnitId(),
                    entity.getPurpose(),
                    entity.getWorkOrderId(),
                    entity.getStatus(),
                    entity.getRejectionReason(),
                    entity.getSubmittedAt(),
                    entity.getDecidedAt(),
                    entity.getDecidedByUserId(),
                    labels == null ? null : labels.workOrderNumber(),
                    labels == null ? null : labels.itemSummary());
        }
    }

    public record MaterialRequestLineResponse(
            UUID id,
            UUID inventoryItemId,
            UUID serialUnitId,
            BigDecimal requestedQuantity,
            BigDecimal approvedQuantity,
            BigDecimal handedOverQuantity,
            BigDecimal receivedQuantity,
            BigDecimal returnedQuantity,
            BigDecimal usedQuantity,
            BigDecimal transferredQuantity,
            UUID currentHolderUserId) {

        static MaterialRequestLineResponse from(MaterialRequestLineEntity entity) {
            return new MaterialRequestLineResponse(
                    entity.getId(),
                    entity.getInventoryItemId(),
                    entity.getSerialUnitId(),
                    entity.getRequestedQuantity(),
                    entity.getApprovedQuantity(),
                    entity.getHandedOverQuantity(),
                    entity.getReceivedQuantity(),
                    entity.getReturnedQuantity(),
                    entity.getUsedQuantity(),
                    entity.getTransferredQuantity(),
                    entity.getCurrentHolderUserId());
        }
    }

    public record MaterialRequestDetailResponse(
            MaterialRequestSummaryResponse request, List<MaterialRequestLineResponse> lines) {

        static MaterialRequestDetailResponse from(MaterialRequestView view) {
            return from(view, Map.of());
        }

        static MaterialRequestDetailResponse from(
                MaterialRequestView view,
                Map<UUID, MaterialRequestManagementService.MaterialRequestSummaryLabels> labels) {
            return new MaterialRequestDetailResponse(
                    MaterialRequestSummaryResponse.from(view.request(), labels.get(view.request().getId())),
                    view.lines().stream().map(MaterialRequestLineResponse::from).toList());
        }
    }

    public record MaterialEventResponse(
            UUID id,
            String eventType,
            UUID actorUserId,
            UUID materialRequestId,
            UUID inventoryItemId,
            UUID serialUnitId,
            UUID stockLocationId,
            BigDecimal quantity,
            Instant createdAt) {

        static MaterialEventResponse from(MaterialEventEntity entity) {
            return new MaterialEventResponse(
                    entity.getId(),
                    entity.getEventType(),
                    entity.getActorUserId(),
                    entity.getMaterialRequestId(),
                    entity.getInventoryItemId(),
                    entity.getSerialUnitId(),
                    entity.getStockLocationId(),
                    entity.getQuantity(),
                    entity.getCreatedAt());
        }
    }

    public record PagedMaterialEventsResponse(
            List<MaterialEventResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedMaterialEventsResponse from(Page<MaterialEventEntity> page) {
            return new PagedMaterialEventsResponse(
                    page.getContent().stream().map(MaterialEventResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    public record PagedMaterialRequestsResponse(
            List<MaterialRequestSummaryResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedMaterialRequestsResponse from(
                Page<MaterialRequestEntity> page,
                Map<UUID, MaterialRequestManagementService.MaterialRequestSummaryLabels> labels) {
            return new PagedMaterialRequestsResponse(
                    page.getContent().stream()
                            .map(entity -> MaterialRequestSummaryResponse.from(entity, labels.get(entity.getId())))
                            .toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}