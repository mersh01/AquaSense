package com.aquasense.fieldwork.api;

import com.aquasense.fieldwork.infrastructure.FieldReview;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FieldReviewView(
        UUID id, UUID workOrderId, String issueType, String status, String serialNumber, String model,
        BigDecimal reading, BigDecimal oldReading, String replacementReason, Instant measuredAt,
        BigDecimal latitude, BigDecimal longitude, String notes, String reason, Instant submittedAt,
        Instant decidedAt, int photoCount, String readingStatus) {
    public static FieldReviewView from(FieldReview review) {
        return new FieldReviewView(review.id(), review.workOrderId(), review.issueType(), review.status(),
                review.serialNumber(), review.model(), review.reading(), review.oldReading(),
                review.replacementReason(), review.measuredAt(), review.latitude(), review.longitude(),
                review.notes(), review.reason(), review.submittedAt(), review.decidedAt(),
                review.photoIds().length, review.readingStatus());
    }
}
