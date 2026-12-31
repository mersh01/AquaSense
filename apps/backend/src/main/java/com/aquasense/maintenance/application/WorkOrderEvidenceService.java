package com.aquasense.maintenance.application;

import com.aquasense.inventory.api.InventoryItemLookupApi;
import com.aquasense.inventory.api.InventoryStockIssueApi;
import com.aquasense.file.api.FieldPhotoApi;
import com.aquasense.file.api.FileQueryApi;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderEvidencePhotoEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderEvidencePhotoRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderFieldEvidenceEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderFieldEvidenceRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderPartUsedEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderPartUsedRepository;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WorkOrderEvidenceService {

    private final WorkOrderManagementService workOrderManagementService;
    private final WorkOrderFieldEvidenceRepository evidenceRepository;
    private final WorkOrderEvidencePhotoRepository photoRepository;
    private final WorkOrderPartUsedRepository partUsedRepository;
    private final InventoryStockIssueApi inventoryStockIssueApi;
    private final InventoryItemLookupApi inventoryItemLookupApi;
    private final MaintenanceAccessContext maintenanceAccessContext;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final FileQueryApi fileQueryApi;
    private final FieldPhotoApi fieldPhotoApi;

    public WorkOrderEvidenceService(
            WorkOrderManagementService workOrderManagementService,
            WorkOrderFieldEvidenceRepository evidenceRepository,
            WorkOrderEvidencePhotoRepository photoRepository,
            WorkOrderPartUsedRepository partUsedRepository,
            InventoryStockIssueApi inventoryStockIssueApi,
            InventoryItemLookupApi inventoryItemLookupApi,
            MaintenanceAccessContext maintenanceAccessContext,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            FileQueryApi fileQueryApi,
            FieldPhotoApi fieldPhotoApi) {
        this.workOrderManagementService = workOrderManagementService;
        this.evidenceRepository = evidenceRepository;
        this.photoRepository = photoRepository;
        this.partUsedRepository = partUsedRepository;
        this.inventoryStockIssueApi = inventoryStockIssueApi;
        this.inventoryItemLookupApi = inventoryItemLookupApi;
        this.maintenanceAccessContext = maintenanceAccessContext;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.fileQueryApi = fileQueryApi;
        this.fieldPhotoApi = fieldPhotoApi;
    }

    @Transactional(readOnly = true)
    public List<EvidenceView> listForWorkOrder(UUID workOrderId) {
        WorkOrderEntity workOrder = workOrderManagementService.get(workOrderId);
        UUID tenantId = workOrder.getTenantId();
        return evidenceRepository.findByTenantIdAndWorkOrderIdOrderByRecordedAtDesc(tenantId, workOrderId).stream()
                .map(entity -> toView(tenantId, entity))
                .toList();
    }

    @Transactional
    public EvidenceView record(
            UUID workOrderId,
            String inspectionNotes,
            String installationDetails,
            List<PhotoInput> photos,
            List<PartInput> partsUsed) {
        WorkOrderEntity workOrder = workOrderManagementService.get(workOrderId);
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, workOrder.getOrganizationUnitId());
        return saveEvidence(workOrder, userId, inspectionNotes, installationDetails, photos, partsUsed);
    }

    void recordFieldEvidence(AssignedWorkOrderService.LockedAssignment assignment, String notes, List<String> uris) {
        WorkOrderEntity order = assignment.order();
        List<PhotoInput> photos = new ArrayList<>();
        for (String uri : uris) {
            UUID id = UUID.fromString(uri.substring("aquasense-file://".length()));
            fieldPhotoApi.requireOwned(id, order.getAssignedTo());
            photos.add(new PhotoInput(uri, null));
        }
        saveEvidence(order, order.getAssignedTo(), notes, null, photos, List.of());
    }

    private EvidenceView saveEvidence(
            WorkOrderEntity workOrder, UUID userId, String inspectionNotes, String installationDetails,
            List<PhotoInput> photos, List<PartInput> partsUsed) {
        UUID tenantId = workOrder.getTenantId();
        UUID workOrderId = workOrder.getId();

        boolean hasContent = (inspectionNotes != null && !inspectionNotes.isBlank())
                || (installationDetails != null && !installationDetails.isBlank())
                || (photos != null && !photos.isEmpty())
                || (partsUsed != null && !partsUsed.isEmpty());
        if (!hasContent) {
            throw new EmptyWorkOrderEvidenceException();
        }

        WorkOrderFieldEvidenceEntity evidence = new WorkOrderFieldEvidenceEntity();
        evidence.setTenantId(tenantId);
        evidence.setWorkOrderId(workOrderId);
        evidence.setInspectionNotes(inspectionNotes);
        evidence.setInstallationDetails(installationDetails);
        evidence.setRecordedBy(userId);
        WorkOrderFieldEvidenceEntity savedEvidence = evidenceRepository.save(evidence);

        List<WorkOrderEvidencePhotoEntity> savedPhotos = new ArrayList<>();
        if (photos != null) {
            for (PhotoInput photo : photos) {
                if (photo.storageUri() != null && photo.storageUri().startsWith("aquasense-file://")) {
                    fileQueryApi.assertReadableStorageUri(tenantId, photo.storageUri());
                }
                WorkOrderEvidencePhotoEntity entity = new WorkOrderEvidencePhotoEntity();
                entity.setTenantId(tenantId);
                entity.setEvidenceId(savedEvidence.getId());
                entity.setStorageUri(photo.storageUri());
                entity.setCaption(photo.caption());
                savedPhotos.add(photoRepository.save(entity));
            }
        }

        List<WorkOrderPartUsedEntity> savedParts = new ArrayList<>();
        String reference = "WO-" + workOrderId;
        if (partsUsed != null && !partsUsed.isEmpty()) {
            if (workOrder.getAssignedTo() == null) {
                throw new InvalidWorkOrderEvidenceException(
                        "Parts can be issued only after the work order is assigned to a technician");
            }
            if (WorkOrderEntity.STATUS_COMPLETED.equals(workOrder.getStatus())
                    || WorkOrderEntity.STATUS_CANCELLED.equals(workOrder.getStatus())) {
                throw new InvalidWorkOrderEvidenceException("Parts cannot be issued on a closed work order");
            }
            for (PartInput part : partsUsed) {
                InventoryStockIssueApi.StockIssueResult issue = inventoryStockIssueApi.issueForWorkOrder(
                        workOrderId,
                        workOrder.getAssignedTo(),
                        part.inventoryItemId(),
                        part.stockLocationId(),
                        part.quantity(),
                        reference,
                        part.notes() != null ? part.notes() : "Work order parts used");
                WorkOrderPartUsedEntity entity = new WorkOrderPartUsedEntity();
                entity.setTenantId(tenantId);
                entity.setWorkOrderId(workOrderId);
                entity.setEvidenceId(savedEvidence.getId());
                entity.setInventoryItemId(part.inventoryItemId());
                entity.setStockLocationId(part.stockLocationId());
                entity.setQuantity(part.quantity());
                entity.setStockMovementId(issue.stockMovementId());
                entity.setNotes(part.notes());
                savedParts.add(partUsedRepository.save(entity));
            }
        }

        return new EvidenceView(
                savedEvidence.getId(),
                savedEvidence.getWorkOrderId(),
                savedEvidence.getInspectionNotes(),
                savedEvidence.getInstallationDetails(),
                savedEvidence.getRecordedBy(),
                savedEvidence.getRecordedAt(),
                savedPhotos.stream()
                        .map(p -> new PhotoView(p.getId(), p.getStorageUri(), p.getCaption()))
                        .toList(),
                labeledParts(workOrder.getTenantId(), savedParts));
    }

    private EvidenceView toView(UUID tenantId, WorkOrderFieldEvidenceEntity entity) {
        List<WorkOrderEvidencePhotoEntity> photos =
                photoRepository.findByTenantIdAndEvidenceIdOrderByIdAsc(tenantId, entity.getId());
        List<WorkOrderPartUsedEntity> parts =
                partUsedRepository.findByTenantIdAndEvidenceIdOrderByIdAsc(tenantId, entity.getId());
        return new EvidenceView(
                entity.getId(),
                entity.getWorkOrderId(),
                entity.getInspectionNotes(),
                entity.getInstallationDetails(),
                entity.getRecordedBy(),
                entity.getRecordedAt(),
                photos.stream().map(p -> new PhotoView(p.getId(), p.getStorageUri(), p.getCaption())).toList(),
                labeledParts(tenantId, parts));
    }

    private List<PartView> labeledParts(UUID tenantId, List<WorkOrderPartUsedEntity> parts) {
        Map<UUID, InventoryItemLookupApi.ItemLabel> labels = inventoryItemLookupApi.labelsForItems(
                tenantId, parts.stream().map(WorkOrderPartUsedEntity::getInventoryItemId).toList());
        return parts.stream()
                .map(p -> {
                    InventoryItemLookupApi.ItemLabel label = labels.get(p.getInventoryItemId());
                    return new PartView(
                            p.getId(),
                            p.getInventoryItemId(),
                            p.getStockLocationId(),
                            p.getQuantity(),
                            p.getStockMovementId(),
                            p.getNotes(),
                            label == null ? null : label.itemCode(),
                            label == null ? null : label.name());
                })
                .toList();
    }

    public record PhotoInput(String storageUri, String caption) {}

    public record PartInput(UUID inventoryItemId, UUID stockLocationId, BigDecimal quantity, String notes) {}

    public record PhotoView(UUID id, String storageUri, String caption) {}

    public record PartView(
            UUID id,
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            UUID stockMovementId,
            String notes,
            String itemCode,
            String itemName) {}

    public record EvidenceView(
            UUID id,
            UUID workOrderId,
            String inspectionNotes,
            String installationDetails,
            UUID recordedBy,
            java.time.Instant recordedAt,
            List<PhotoView> photos,
            List<PartView> partsUsed) {}
}