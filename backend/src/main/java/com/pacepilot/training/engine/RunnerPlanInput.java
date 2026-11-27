package com.pacepilot.training.engine;

import com.pacepilot.onboarding.ExperienceLevel;
import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.onboarding.RecoveryStatus;
import com.pacepilot.performance.DistanceLabel;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record RunnerPlanInput(
    ExperienceLevel experienceLevel,
    Integer experienceMonths,
    Integer weeklyFrequency,
    BigDecimal avgWeeklyDistanceKm,
    BigDecimal comfortableDistanceKm,
    Integer maxSessionMinutes,
    Integer fatigueLevel,
    RecoveryStatus recoveryStatus,
    boolean activePain,
    List<DayOfWeek> trainingDays,
    List<ObjectiveType> objectives,
    LocalDate targetRaceDate,
    Integer targetTimeSeconds,
    List<PersonalRecordInput> personalRecords
) {
    public record PersonalRecordInput(DistanceLabel distanceLabel, int timeSeconds) {
    }
}
