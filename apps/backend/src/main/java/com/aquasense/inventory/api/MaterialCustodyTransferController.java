package com.aquasense.inventory.api;

import com.aquasense.inventory.application.MaterialCustodyTransferService;
import com.aquasense.inventory.application.MaterialCustodyTransferService.TransferLine;
import com.aquasense.inventory.application.MaterialCustodyTransferService.TransferView;
import com.aquasense.inventory.infrastructure.MaterialCustodyTransferEntity;
import com.aquasense.inventory.infrastructure.MaterialCustodyTransferLineEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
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
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/material-transfers")
public class MaterialCustodyTransferController {

    private static final int MAX_PAGE_SIZE = 100;

    private final MaterialCustodyTransferService materialCustodyTransferService;

    public MaterialCustodyTransferController(MaterialCustodyTransferService materialCustodyTransferService) {
        this.materialCustodyTransferService = materialCustodyTransferService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.read\")")
    PagedTransfersResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<MaterialCustodyTransferEntity> result = materialCustodyTransferService.list(
                status, PageRequest.of(page, safeSize, Sort.by("submittedAt").descending()));
        return PagedTransfersResponse.from(result);
    }

    @GetMapping("/{transferId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.read\")")
    TransferDetailResponse get(@PathVariable UUID transferId) {
        return TransferDetailResponse.from(materialCustodyTransferService.getView(transferId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.request\")")
    TransferDetailResponse submit(@Valid @RequestBody SubmitTransferRequest request) {
        return TransferDetailResponse.from(materialCustodyTransferService.submit(
                request.toUserId(),
                request.notes(),
                request.lines().stream()
                        .map(line -> new TransferLine(line.inventoryItemId(), line.serialUnitId(), line.quantity()))
                        .toList()));
    }

    @PostMapping("/{transferId}/accept")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.receive\")")
    TransferDetailResponse accept(@PathVariable UUID transferId) {
        return TransferDetailResponse.from(materialCustodyTransferService.accept(transferId));
    }

    @PostMapping("/{transferId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.receive\")")
    TransferDetailResponse reject(
            @PathVariable UUID transferId, @Valid @RequestBody(required = false) RejectTransferRequest request) {
        String reason = request == null ? null : request.reason();
        return TransferDetailResponse.from(materialCustodyTransferService.reject(transferId, reason));
    }

    @PostMapping("/{transferId}/cancel")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.request\")")
    TransferDetailResponse cancel(@PathVariable UUID transferId) {
        return TransferDetailResponse.from(materialCustodyTransferService.cancel(transferId));
    }

    public record SubmitTransferRequest(
            @NotNull UUID toUserId,
            @Size(max = 2000) String notes,
            @NotEmpty List<@Valid SubmitTransferLine> lines) {}

    public record SubmitTransferLine(
            @NotNull UUID inventoryItemId,
            UUID serialUnitId,
            @NotNull @Positive @Digits(integer = 16, fraction = 4) BigDecimal quantity) {}

    public record RejectTransferRequest(@Size(max = 2000) String reason) {}

    public record TransferSummaryResponse(
            UUID id,
            UUID fromUserId,
            UUID toUserId,
            UUID organizationUnitId,
            String status,
            String notes,
            String rejectionReason,
            Instant submittedAt,
            Instant decidedAt,
            UUID decidedByUserId) {

        static TransferSummaryResponse from(MaterialCustodyTransferEntity entity) {
            return new TransferSummaryResponse(
                    entity.getId(),
                    entity.getFromUserId(),
                    entity.getToUserId(),
                    entity.getOrganizationUnitId(),
                    entity.getStatus(),
                    entity.getNotes(),
                    entity.getRejectionReason(),
                    entity.getSubmittedAt(),
                    entity.getDecidedAt(),
                    entity.getDecidedByUserId());
        }
    }

    public record TransferLineResponse(
            UUID id, UUID inventoryItemId, UUID serialUnitId, BigDecimal quantity) {

        static TransferLineResponse from(MaterialCustodyTransferLineEntity entity) {
            return new TransferLineResponse(
                    entity.getId(), entity.getInventoryItemId(), entity.getSerialUnitId(), entity.getQuantity());
        }
    }

    public record TransferDetailResponse(TransferSummaryResponse transfer, List<TransferLineResponse> lines) {

        static TransferDetailResponse from(TransferView view) {
            return new TransferDetailResponse(
                    TransferSummaryResponse.from(view.transfer()),
                    view.lines().stream().map(TransferLineResponse::from).toList());
        }
    }

    public record PagedTransfersResponse(
            List<TransferSummaryResponse> content, int page, int size, long totalElements, int totalPages) {

        static PagedTransfersResponse from(Page<MaterialCustodyTransferEntity> page) {
            return new PagedTransfersResponse(
                    page.getContent().stream().map(TransferSummaryResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}
