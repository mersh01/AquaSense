package com.aquasense.fieldwork.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FieldSubmission(
        @NotNull UUID operationId,
        @NotNull Instant expectedUpdatedAt,
        @NotBlank @Size(max = 2000) String notes,
        @NotEmpty @Size(max = 8) List<@NotBlank @Pattern(regexp =
                "aquasense-file://[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}") String> photoUris,
        @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @PositiveOrZero @DecimalMax("99999999.99") BigDecimal accuracyMeters,
        UUID unitId,
        @Size(max = 150) String serialNumber,
        @PositiveOrZero @Digits(integer = 14, fraction = 6) BigDecimal reading,
        @PositiveOrZero @Digits(integer = 14, fraction = 6) BigDecimal oldReading,
        @Size(max = 1000) String replacementReason,
        @NotNull @PastOrPresent Instant measuredAt) {}
