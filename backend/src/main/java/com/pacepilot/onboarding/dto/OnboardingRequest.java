package com.pacepilot.onboarding.dto;

import com.pacepilot.onboarding.ExperienceLevel;
import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.onboarding.RecoveryStatus;
import com.pacepilot.performance.DistanceLabel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record OnboardingRequest(
    @NotBlank @Size(min = 2, max = 120) String fullName,
    @NotNull @Min(13) @Max(100) Integer age,
    @DecimalMin("20.0") @DecimalMax("300.0") BigDecimal weightKg,
    @DecimalMin("80.0") @DecimalMax("250.0") BigDecimal heightCm,
    @NotBlank @Pattern(regexp = "en|fr") String preferredLanguage,
    @NotBlank @Size(max = 64) String timeZone,
    @NotNull ExperienceLevel experienceLevel,
    @Min(0) @Max(720) Integer experienceMonths,
    @Min(0) @Max(14) Integer weeklyFrequency,
    @DecimalMin("0.0") @DecimalMax("500.0") BigDecimal avgWeeklyDistanceKm,
    @DecimalMin("0.0") @DecimalMax("200.0") BigDecimal comfortableDistanceKm,
    @NotEmpty List<@NotNull ObjectiveType> objectives,
    LocalDate targetRaceDate,
    @Min(1) Integer targetTimeSeconds,
    @NotNull @Min(1) @Max(7) Integer trainingDaysPerWeek,
    @NotNull @Size(min = 1, max = 7) List<@NotNull DayOfWeek> preferredTrainingDays,
    @Size(max = 7) List<@NotNull DayOfWeek> restDays,
    @Min(10) @Max(360) Integer maxSessionMinutes,
    @NotNull @Min(1) @Max(10) Integer fatigueLevel,
    @NotNull RecoveryStatus recoveryStatus,
    @Size(max = 2000) String injuries,
    @Size(max = 2000) String currentPain,
    @DecimalMin("0.0") @DecimalMax("24.0") BigDecimal sleepHours,
    @Valid @Size(max = 6) List<PersonalRecordDto> personalRecords
) {
    public record PersonalRecordDto(
        @NotNull DistanceLabel distanceLabel,
        @NotNull @Min(1) Integer timeSeconds,
        LocalDate achievedOn
    ) {
    }
}
