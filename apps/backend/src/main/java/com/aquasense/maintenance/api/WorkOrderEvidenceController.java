package com.aquasense.maintenance.api;

import com.aquasense.maintenance.application.WorkOrderEvidenceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/maintenance/work-orders/{workOrderId}/evidence")
public class WorkOrderEvidenceController {

    private final WorkOrderEvidenceService workOrderEvidenceService;

    public WorkOrderEvidenceController(WorkOrderEvidenceService workOrderEvidenceService) {
        this.workOrderEvidenceService = workOrderEvidenceService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.read\")")
    List<EvidenceResponse> list(@PathVariable UUID workOrderId) {
        return workOrderEvidenceService.listForWorkOrder(workOrderId).stream()
                .map(EvidenceResponse::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"maintenance.workorder.manage\")")
    EvidenceResponse record(@PathVariable UUID workOrderId, @Valid @RequestBody RecordEvidenceRequest request) {
        return EvidenceResponse.from(workOrderEvidenceService.record(
                workOrderId,
                request.inspectionNotes(),
                request.installationDetails(),
                request.photos() == null
                        ? List.of()
                        : request.photos().stream()
                                .map(p -> new WorkOrderEvidenceService.PhotoInput(p.storageUri(), p.caption()))
                                .toList(),
                request.partsUsed() == null
                        ? List.of()
                        : request.partsUsed().stream()
                                .map(p -> new WorkOrderEvidenceService.PartInput(
                                        p.inventoryItemId(),
                                        p.stockLocationId(),
                                        p.quantity(),
                                        p.notes()))
                                .toList()));
    }

    public record RecordEvidenceRequest(
            @Size(max = 8000) String inspectionNotes,
            @Size(max = 8000) String installationDetails,
            List<PhotoRequest> photos,
            List<PartUsedRequest> partsUsed) {}

    public record PhotoRequest(@NotBlank @Size(max = 2000) String storageUri, @Size(max = 500) String caption) {}

    public record PartUsedRequest(
            @NotNull UUID inventoryItemId,
            @NotNull UUID stockLocationId,
            @NotNull @Positive BigDecimal quantity,
            @Size(max = 2000) String notes) {}

    public record EvidenceResponse(
            UUID id,
            UUID workOrderId,
            String inspectionNotes,
            String installationDetails,
            UUID recordedBy,
            Instant recordedAt,
            List<PhotoResponse> photos,
            List<PartUsedResponse> partsUsed) {

        static EvidenceResponse from(WorkOrderEvidenceService.EvidenceView view) {
            return new EvidenceResponse(
                    view.id(),
                    view.workOrderId(),
                    view.inspectionNotes(),
                    view.installationDetails(),
                    view.recordedBy(),
                    view.recordedAt(),
                    view.photos().stream()
                            .map(p -> new PhotoResponse(p.id(), p.storageUri(), p.caption()))
                            .toList(),
                    view.partsUsed().stream()
                            .map(p -> new PartUsedResponse(
                                    p.id(),
                                    p.inventoryItemId(),
                                    p.stockLocationId(),
                                    p.quantity(),
                                    p.stockMovementId(),
                                    p.notes(),
                                    p.itemCode(),
                                    p.itemName()))
                            .toList());
        }
    }

    public record PhotoResponse(UUID id, String storageUri, String caption) {}

    public record PartUsedResponse(
            UUID id,
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            UUID stockMovementId,
            String notes,
            String itemCode,
            String itemName) {}
}