package com.pacepilot.workout.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

public record GpsPointRequest(
    @NotNull @DecimalMin("-90.0") @DecimalMax("90.0")
    BigDecimal latitude,

    @NotNull @DecimalMin("-180.0") @DecimalMax("180.0")
    BigDecimal longitude,

    @DecimalMin("0.0")
    BigDecimal elevationM,

    @DecimalMin("0.0")
    BigDecimal accuracyM,

    @NotNull
    Instant recordedAt
) {
}
