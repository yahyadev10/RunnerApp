package com.pacepilot.onboarding.dto;

import com.pacepilot.onboarding.ExperienceLevel;
import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.onboarding.RecoveryStatus;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record OnboardingData(
    String fullName,
    Integer age,
    BigDecimal weightKg,
    BigDecimal heightCm,
    String preferredLanguage,
    String timeZone,
    ExperienceLevel experienceLevel,
    Integer experienceMonths,
    Integer weeklyFrequency,
    BigDecimal avgWeeklyDistanceKm,
    BigDecimal comfortableDistanceKm,
    List<ObjectiveType> objectives,
    LocalDate targetRaceDate,
    Integer targetTimeSeconds,
    Integer trainingDaysPerWeek,
    List<DayOfWeek> preferredTrainingDays,
    List<DayOfWeek> restDays,
    Integer maxSessionMinutes,
    Integer fatigueLevel,
    RecoveryStatus recoveryStatus,
    String injuries,
    String currentPain,
    BigDecimal sleepHours,
    List<OnboardingRequest.PersonalRecordDto> personalRecords
) {
}
