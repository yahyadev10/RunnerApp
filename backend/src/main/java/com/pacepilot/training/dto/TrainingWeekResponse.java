package com.pacepilot.training.dto;

import com.pacepilot.training.TrainingPhase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TrainingWeekResponse(
    UUID id,
    int weekNumber,
    LocalDate startDate,
    LocalDate endDate,
    TrainingPhase phase,
    BigDecimal targetDistanceKm,
    Integer targetSessions,
    List<WorkoutResponse> workouts
) {
}
