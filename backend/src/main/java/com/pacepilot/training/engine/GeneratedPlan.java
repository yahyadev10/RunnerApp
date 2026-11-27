package com.pacepilot.training.engine;

import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.training.TrainingPhase;
import com.pacepilot.training.WorkoutIntensity;
import com.pacepilot.training.WorkoutType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record GeneratedPlan(
    ObjectiveType objectiveType,
    LocalDate startDate,
    LocalDate endDate,
    int totalWeeks,
    BigDecimal weeklyMileageTargetKm,
    List<GeneratedWeek> weeks
) {
    public record GeneratedWeek(
        int weekNumber,
        LocalDate startDate,
        LocalDate endDate,
        TrainingPhase phase,
        BigDecimal targetDistanceKm,
        int targetSessions,
        List<GeneratedWorkout> workouts
    ) {
    }

    public record GeneratedWorkout(
        LocalDate scheduledDate,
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
        String coachingExplanation
    ) {
    }
}
