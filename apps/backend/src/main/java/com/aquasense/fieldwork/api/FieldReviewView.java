package com.aquasense.fieldwork.api;

import com.aquasense.fieldwork.infrastructure.FieldReview;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FieldReviewView(
        UUID id,
        UUID workOrderId,
        String issueType,
        String status,
        String serialNumber,
        String model,
        BigDecimal reading,
        BigDecimal oldReading,
        String replacementReason,
        Instant measuredAt,
        BigDecimal latitude,
        BigDecimal longitude,
        String notes,
        String reason,
        Instant submittedAt,
        Instant decidedAt,
        int photoCount,
        String readingStatus,
        List<PendingWorkPartView> partsUsed) {

    public record PendingWorkPartView(
            UUID inventoryItemId,
            String inventoryItemCode,
            String inventoryItemName,
            BigDecimal quantity,
            String notes) {}

    public static FieldReviewView from(FieldReview review) {
        return from(review, List.of());
    }

    public static FieldReviewView from(FieldReview review, List<PendingWorkPartView> partsUsed) {
        return new FieldReviewView(
                review.id(),
                review.workOrderId(),
                review.issueType(),
                review.status(),
                review.serialNumber(),
                review.model(),
                review.reading(),
                review.oldReading(),
                review.replacementReason(),
                review.measuredAt(),
                review.latitude(),
                review.longitude(),
                review.notes(),
                review.reason(),
                review.submittedAt(),
                review.decidedAt(),
                review.photoIds().length,
                review.readingStatus(),
                partsUsed == null ? List.of() : partsUsed);
    }
}
