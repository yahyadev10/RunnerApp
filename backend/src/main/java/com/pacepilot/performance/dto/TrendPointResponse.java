package com.pacepilot.performance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TrendPointResponse(
    LocalDate periodStart,
    LocalDate periodEnd,
    int runCount,
    BigDecimal distanceKm,
    long durationSeconds,
    Integer avgPaceSecPerKm,
    int plannedSessions,
    int completedPlannedSessions,
    BigDecimal plannedDistanceKm
) {
}
