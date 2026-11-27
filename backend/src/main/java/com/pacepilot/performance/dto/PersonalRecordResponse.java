package com.pacepilot.performance.dto;

import com.pacepilot.performance.DistanceLabel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PersonalRecordResponse(
    UUID id,
    DistanceLabel distanceLabel,
    BigDecimal targetDistanceKm,
    BigDecimal actualDistanceKm,
    int timeSeconds,
    LocalDate achievedOn,
    UUID completedWorkoutId
) {
}
