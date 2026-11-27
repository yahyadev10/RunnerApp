package com.pacepilot.performance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PerformanceSummaryResponse(
    String range,
    LocalDate from,
    LocalDate to,
    int runCount,
    BigDecimal totalDistanceKm,
    long totalDurationSeconds,
    Integer avgPaceSecPerKm,
    BigDecimal longestRunKm,
    BigDecimal currentWeekDistanceKm,
    BigDecimal currentMonthDistanceKm,
    int plannedSessions,
    int completedPlannedSessions,
    BigDecimal plannedDistanceKm,
    BigDecimal distanceCompletionPct,
    BigDecimal consistencyPct,
    Integer avgRpe,
    Integer avgTiredness,
    Integer avgRecovery,
    int painReports,
    PreviousPeriodResponse previousPeriod,
    List<WorkoutComparisonResponse> recentComparisons,
    List<PersonalRecordResponse> personalRecords,
    List<PerformanceInsightResponse> insights
) {
}
