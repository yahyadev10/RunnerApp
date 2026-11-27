package com.pacepilot.performance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record WorkoutComparisonResponse(
    UUID completedWorkoutId,
    UUID plannedWorkoutId,
    LocalDate date,
    String workoutType,
    BigDecimal plannedDistanceKm,
    BigDecimal actualDistanceKm,
    Integer plannedPaceSecPerKm,
    Integer actualPaceSecPerKm,
    Integer paceDeltaSecPerKm,
    BigDecimal distanceDeltaKm,
    Integer rpe
) {
}
