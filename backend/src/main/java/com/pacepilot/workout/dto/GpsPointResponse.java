package com.pacepilot.workout.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record GpsPointResponse(
    Long id,
    Integer sequenceNumber,
    BigDecimal latitude,
    BigDecimal longitude,
    BigDecimal elevationM,
    BigDecimal accuracyM,
    Instant recordedAt
) {
}
