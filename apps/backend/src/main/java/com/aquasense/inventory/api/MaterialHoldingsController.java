package com.aquasense.inventory.api;

import com.aquasense.inventory.application.MaterialHoldingsService;
import com.aquasense.inventory.application.MaterialHoldingsService.HoldingsView;
import com.aquasense.inventory.application.MaterialHoldingsService.PendingReceipt;
import com.aquasense.inventory.application.MaterialHoldingsService.QuantityHolding;
import com.aquasense.inventory.application.MaterialHoldingsService.SerialHolding;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/material-holdings")
public class MaterialHoldingsController {

    private final MaterialHoldingsService materialHoldingsService;

    public MaterialHoldingsController(MaterialHoldingsService materialHoldingsService) {
        this.materialHoldingsService = materialHoldingsService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"inventory.material.read\")")
    MaterialHoldingsResponse get(@RequestParam(required = false) UUID holderUserId) {
        HoldingsView view = materialHoldingsService.listForHolder(holderUserId);
        return MaterialHoldingsResponse.from(view);
    }

    public record MaterialHoldingsResponse(
            UUID holderUserId,
            UUID custodyStockLocationId,
            List<QuantityHoldingResponse> quantityHoldings,
            List<SerialHoldingResponse> serialHoldings,
            List<PendingReceiptResponse> awaitingReceipt) {

        static MaterialHoldingsResponse from(HoldingsView view) {
            return new MaterialHoldingsResponse(
                    view.holderUserId(),
                    view.custodyStockLocationId(),
                    view.quantityHoldings().stream().map(QuantityHoldingResponse::from).toList(),
                    view.serialHoldings().stream().map(SerialHoldingResponse::from).toList(),
                    view.awaitingReceipt().stream().map(PendingReceiptResponse::from).toList());
        }
    }

    public record QuantityHoldingResponse(
            UUID inventoryItemId, UUID stockLocationId, BigDecimal quantityOnHand, BigDecimal quantityReserved) {

        static QuantityHoldingResponse from(QuantityHolding holding) {
            return new QuantityHoldingResponse(
                    holding.inventoryItemId(),
                    holding.stockLocationId(),
                    holding.quantityOnHand(),
                    holding.quantityReserved());
        }
    }

    public record SerialHoldingResponse(UUID serialUnitId, UUID inventoryItemId, String serialNumber, String status) {
        static SerialHoldingResponse from(SerialHolding holding) {
            return new SerialHoldingResponse(
                    holding.serialUnitId(), holding.inventoryItemId(), holding.serialNumber(), holding.status());
        }
    }

    public record PendingReceiptResponse(
            UUID materialRequestId,
            String status,
            String purpose,
            UUID sourceStockLocationId,
            Instant submittedAt) {

        static PendingReceiptResponse from(PendingReceipt pending) {
            return new PendingReceiptResponse(
                    pending.materialRequestId(),
                    pending.status(),
                    pending.purpose(),
                    pending.sourceStockLocationId(),
                    pending.submittedAt());
        }
    }
}