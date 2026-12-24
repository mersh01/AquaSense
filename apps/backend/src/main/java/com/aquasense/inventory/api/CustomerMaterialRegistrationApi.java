package com.aquasense.inventory.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Registers materials to a customer connection after approved, finalized field or work-order completion. */
public interface CustomerMaterialRegistrationApi {

    void registerProcessedFieldMeter(
            UUID tenantId,
            UUID fieldReviewId,
            UUID workOrderId,
            UUID customerId,
            UUID serviceConnectionId,
            UUID serialUnitId,
            UUID deviceId,
            UUID registeredByUserId);

    void registerPartsForProcessedFieldReview(
            UUID tenantId,
            UUID fieldReviewId,
            UUID workOrderId,
            UUID customerId,
            UUID serviceConnectionId,
            UUID registeredByUserId,
            List<PartRegistrationLine> parts);

    record PartRegistrationLine(UUID inventoryItemId, BigDecimal quantity, UUID stockMovementId) {}
}