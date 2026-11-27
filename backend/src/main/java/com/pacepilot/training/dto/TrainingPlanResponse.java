package com.pacepilot.training.dto;

import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.training.PlanStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record TrainingPlanResponse(
    UUID id,
    ObjectiveType objectiveType,
    LocalDate startDate,
    LocalDate endDate,
    int totalWeeks,
    BigDecimal weeklyMileageTargetKm,
    PlanStatus status,
    Instant createdAt,
    List<TrainingWeekResponse> weeks
) {
}
