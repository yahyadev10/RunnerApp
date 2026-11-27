package com.pacepilot.training.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pacepilot.onboarding.ExperienceLevel;
import com.pacepilot.onboarding.ObjectiveType;
import com.pacepilot.onboarding.RecoveryStatus;
import com.pacepilot.performance.DistanceLabel;
import com.pacepilot.training.TrainingPhase;
import com.pacepilot.training.WorkoutType;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TrainingPlanGeneratorTest {

    private final TrainingPlanGenerator generator = new TrainingPlanGenerator();

    @Test
    void buildsRacePlanEndingOnRaceDate() {
        LocalDate today = LocalDate.of(2026, 1, 5);
        LocalDate raceDate = LocalDate.of(2026, 3, 15);
        RunnerPlanInput input = new RunnerPlanInput(
            ExperienceLevel.INTERMEDIATE,
            18,
            4,
            BigDecimal.valueOf(25),
            BigDecimal.valueOf(8),
            60,
            4,
            RecoveryStatus.GOOD,
            false,
            List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY),
            List.of(ObjectiveType.RACE_10K),
            raceDate,
            3300,
            List.of(new RunnerPlanInput.PersonalRecordInput(DistanceLabel.FIVE_K, 1500))
        );

        GeneratedPlan plan = generator.generate(input, today);

        assertThat(plan.objectiveType()).isEqualTo(ObjectiveType.RACE_10K);
        assertThat(plan.startDate()).isEqualTo(today);
        assertThat(plan.totalWeeks()).isEqualTo(10);
        assertThat(plan.endDate()).isEqualTo(plan.startDate().plusWeeks(10).minusDays(1));
        assertThat(plan.weeks()).hasSize(10);
        assertThat(plan.weeks().get(0).phase()).isEqualTo(TrainingPhase.BASE_BUILDING);
        assertThat(plan.weeks().get(9).phase()).isEqualTo(TrainingPhase.TAPERING);

        GeneratedPlan.GeneratedWorkout race = plan.weeks().stream()
            .flatMap(week -> week.workouts().stream())
            .filter(workout -> workout.workoutType() == WorkoutType.RACE)
            .findFirst()
            .orElseThrow();
        assertThat(race.scheduledDate()).isEqualTo(raceDate);
        assertThat(race.plannedDistanceKm()).isEqualByComparingTo("10.0");
        assertThat(race.estimatedDurationSeconds()).isEqualTo(3300);
        assertThat(race.targetPaceMinSecPerKm()).isEqualTo(326);
        assertThat(race.targetPaceMaxSecPerKm()).isEqualTo(334);

        BigDecimal firstWeek = plan.weeks().get(0).targetDistanceKm();
        BigDecimal peakWeek = plan.weeklyMileageTargetKm();
        assertThat(peakWeek).isGreaterThan(firstWeek);

        for (GeneratedPlan.GeneratedWeek week : plan.weeks()) {
            assertThat(week.workouts()).hasSize(7);
            assertThat(week.workouts().stream()
                .map(GeneratedPlan.GeneratedWorkout::scheduledDate)
                .distinct()
                .count()).isEqualTo(7);
            assertThat(week.workouts()).allSatisfy(workout -> {
                assertThat(workout.scheduledDate())
                    .isBetween(week.startDate(), week.endDate());
                assertThat(workout.intensity()).isNotNull();
                assertThat(workout.purpose()).isNotBlank();
                assertThat(workout.coachingExplanation()).isNotBlank();
                if (workout.workoutType() != WorkoutType.REST_DAY
                    && workout.workoutType() != WorkoutType.CROSS_TRAINING
                    && workout.workoutType() != WorkoutType.RACE) {
                    assertThat(workout.plannedDistanceKm()).isNotNull();
                    assertThat(workout.targetPaceMinSecPerKm()).isNotNull();
                    assertThat(workout.targetPaceMaxSecPerKm())
                        .isGreaterThan(workout.targetPaceMinSecPerKm());
                }
            });
            week.workouts().stream()
                .filter(workout -> workout.workoutType() != WorkoutType.REST_DAY)
                .forEach(workout -> {
                    if (workout.estimatedDurationSeconds() != null) {
                        assertThat(workout.estimatedDurationSeconds()).isLessThanOrEqualTo(3600);
                    }
                });
        }
    }

    @Test
    void usesExperienceFallbackWhenNoPersonalRecord() {
        RunnerPlanInput input = new RunnerPlanInput(
            ExperienceLevel.BEGINNER,
            null,
            3,
            null,
            null,
            30,
            5,
            RecoveryStatus.FAIR,
            false,
            List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY),
            List.of(ObjectiveType.START_RUNNING),
            null,
            null,
            List.of()
        );

        GeneratedPlan plan = generator.generate(input, LocalDate.of(2026, 1, 5));

        assertThat(plan.objectiveType()).isEqualTo(ObjectiveType.START_RUNNING);
        assertThat(plan.totalWeeks()).isEqualTo(6);
        assertThat(plan.weeks()).hasSize(6);
        assertThat(plan.weeks().get(0).workouts()).hasSize(7);
        assertThat(plan.weeklyMileageTargetKm()).isPositive();

        GeneratedPlan.GeneratedWorkout easy = plan.weeks().stream()
            .flatMap(week -> week.workouts().stream())
            .filter(workout -> workout.workoutType() == WorkoutType.EASY_RUN)
            .findFirst()
            .orElseThrow();
        assertThat(easy.targetPaceMinSecPerKm()).isBetween(240, 720);
        assertThat(easy.estimatedDurationSeconds()).isLessThanOrEqualTo(1800);
    }

    @Test
    void handlesRaceInsideTheFirstWeek() {
        LocalDate today = LocalDate.of(2026, 1, 5);
        LocalDate raceDate = today.plusDays(4);
        RunnerPlanInput input = new RunnerPlanInput(
            ExperienceLevel.ADVANCED,
            48,
            5,
            BigDecimal.valueOf(45),
            BigDecimal.valueOf(15),
            75,
            3,
            RecoveryStatus.GOOD,
            false,
            List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            List.of(ObjectiveType.RACE_5K),
            raceDate,
            1200,
            List.of()
        );

        GeneratedPlan plan = generator.generate(input, today);

        assertThat(plan.totalWeeks()).isEqualTo(1);
        assertThat(plan.weeks()).hasSize(1);
        assertThat(plan.weeks().get(0).workouts())
            .filteredOn(workout -> workout.workoutType() == WorkoutType.RACE)
            .singleElement()
            .satisfies(workout -> assertThat(workout.scheduledDate()).isEqualTo(raceDate));
    }

    @Test
    void rejectsRacePlanWithoutRaceDate() {
        RunnerPlanInput input = new RunnerPlanInput(
            ExperienceLevel.INTERMEDIATE,
            12,
            3,
            BigDecimal.valueOf(20),
            BigDecimal.valueOf(6),
            45,
            4,
            RecoveryStatus.GOOD,
            false,
            List.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY),
            List.of(ObjectiveType.RACE_HALF_MARATHON),
            null,
            null,
            List.of()
        );

        assertThatThrownBy(() -> generator.generate(input, LocalDate.of(2026, 1, 5)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("target race date");
    }
}
