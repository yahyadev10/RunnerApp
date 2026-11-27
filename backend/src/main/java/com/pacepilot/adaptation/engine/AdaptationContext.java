package com.pacepilot.adaptation.engine;

import java.math.BigDecimal;

public record AdaptationContext(
    int recentWorkoutCount,
    Integer avgRpe,
    Integer avgTiredness,
    Integer avgRecovery,
    boolean painReported,
    int plannedSessions,
    int completedPlannedSessions,
    int missedSessions,
    BigDecimal consistencyPct,
    Integer avgPaceDeltaSecPerKm,
    BigDecimal recentWeeklyDistanceKm,
    BigDecimal profileWeeklyDistanceKm,
    int daysSinceLastProgress
) {
}
