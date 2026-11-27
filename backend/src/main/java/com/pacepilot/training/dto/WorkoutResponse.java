package com.pacepilot.training.dto;

import com.pacepilot.training.TrainingPhase;
import com.pacepilot.training.WorkoutIntensity;
import com.pacepilot.training.WorkoutStatus;
import com.pacepilot.training.WorkoutType;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.UUID;

public record WorkoutResponse(
    UUID id,
    UUID planId,
    int weekNumber,
    TrainingPhase phase,
    LocalDate scheduledDate,
    DayOfWeek dayOfWeek,
    WorkoutType workoutType,
    BigDecimal plannedDistanceKm,
    Integer estimatedDurationSeconds,
    Integer targetPaceMinSecPerKm,
    Integer targetPaceMaxSecPerKm,
    WorkoutIntensity intensity,
    String warmupInstructions,
    String mainInstructions,
    String recoveryIntervals,
    String cooldownInstructions,
    String purpose,
    String coachingExplanation,
    WorkoutStatus status
) {
}
